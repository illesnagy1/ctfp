import { dev } from '$app/env';
import { REDIS_URL, SESSION_IDLE_MINUTES } from '$app/env/private';
import { createKeyv } from '@keyv/redis';
import type { Cookies, RequestEvent } from '@sveltejs/kit';
import { Keyv } from 'keyv';
import { z } from 'zod';

const sessionUserSchema = z.object({
  id: z.number(),
  username: z.string(),
  email: z.string(),
  role: z.enum(['ADMIN', 'USER']),
});

const sessionSchema = z.object({
  token: z.jwt(),
  user: sessionUserSchema,
  expiresAt: z.number(),
  createdAt: z.number(),
  lastSeenAt: z.number(),
  ip: z.string(),
  userAgent: z.string(),
});

export type SessionUser = z.infer<typeof sessionUserSchema>;
export type Session = z.infer<typeof sessionSchema>;
/** The cookie methods sessions use, so tests can pass a plain jar. */
type CookieJar = Pick<Cookies, 'get' | 'set' | 'delete'>;
/** What the api's login answers with. */
type Login = Pick<Session, 'token' | 'user' | 'expiresAt'>;

/** A session as its owner sees it in the list; never the token. */
export interface SessionInfo {
  /** The store key: a hash of the cookie, so it can't be used as one. */
  id: string;
  createdAt: string;
  lastSeenAt: string;
  ip: string;
  userAgent: string;
  current: boolean;
}

// Expired entries are only dropped on read; fine for the in-memory store, which only dev uses.
function createStore() {
  const store: Keyv<unknown> = REDIS_URL
    ? createKeyv(REDIS_URL, { namespace: 'session' })
    : new Keyv({ namespace: 'session' });
  // Without a listener, a dropped Redis connection crashes the process. With one, a failed get returns undefined (logged out).
  store.on('error', (error) => console.error('Session store error', error));
  // The adapter never calls process.exit; the open socket would keep the server alive after SIGTERM.
  process.once('sveltekit:shutdown', () => void store.disconnect());
  return store;
}

// Kept on globalThis so the in-memory store survives Vite hot reloads in dev.
const globalStore = globalThis as typeof globalThis & { ctfpSessionStore?: Keyv<unknown> };
const store = (globalStore.ctfpSessionStore ??= createStore());

/** Stores [session] until [ttlSeconds] from now. */
async function storeSession(key: string, session: Session, ttlSeconds: number) {
  if (!(await store.set(key, session, ttlSeconds * 1000))) throw new Error('Could not store the session');
}

// `__Host-`: the browser only accepts it over HTTPS, for this exact host and path `/`, so a subdomain or plain-HTTP
// page can't plant or overwrite it (session fixation). Dev runs on plain HTTP, where the prefix isn't allowed.
export const SESSION_COOKIE = dev ? 'session' : '__Host-session';

/** Seconds [session] may stay unused: the idle timeout, but never past its token's expiry. */
function ttlFor(session: Session) {
  return Math.min(SESSION_IDLE_MINUTES * 60, Math.floor(session.expiresAt - Date.now() / 1000));
}

/** Sessions are stored under a hash of the cookie value, so a leaked store dump can't be replayed as cookies. */
async function storeKey(sessionId: string) {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(sessionId));
  return Buffer.from(digest).toString('base64url');
}

export async function createSession(
  event: Pick<RequestEvent, 'getClientAddress' | 'request'> & { cookies: CookieJar },
  login: Login,
) {
  const { cookies } = event;
  const now = Math.floor(Date.now() / 1000);
  const session: Session = {
    ...login,
    createdAt: now,
    lastSeenAt: now,
    ip: event.getClientAddress(),
    userAgent: event.request.headers.get('user-agent') ?? '',
  };
  // The cookie lasts as long as the token; the store entry ends sooner when idle (see getSession).
  const ttlSeconds = Math.floor(session.expiresAt - Date.now() / 1000);
  if (ttlSeconds <= 0) return;

  // A new login replaces the browser's previous session instead of leaving it valid in the store.
  await deleteSession(cookies);
  const sessionId = Buffer.from(crypto.getRandomValues(new Uint8Array(32))).toString('base64url');
  await storeSession(await storeKey(sessionId), session, ttlFor(session));

  cookies.set(SESSION_COOKIE, sessionId, {
    path: '/',
    httpOnly: true,
    secure: !dev,
    sameSite: 'lax',
    maxAge: ttlSeconds,
  });
}

/** The session for a cookie value, if it exists and hasn't been idle too long; each use restarts the idle timer. */
export async function getSession(sessionId: string): Promise<Session | undefined> {
  const key = await storeKey(sessionId);
  // Treat a stored session that no longer matches the schema as logged out.
  const parsed = sessionSchema.safeParse(await store.get(key));
  // Keyv treats a TTL <= 0 as no expiry, so an expired token must not be stored again.
  if (!parsed.success || ttlFor(parsed.data) <= 0) return undefined;
  // Rewriting the session restarts its idle timer.
  const session = { ...parsed.data, lastSeenAt: Math.floor(Date.now() / 1000) };
  await storeSession(key, session, ttlFor(session));
  return session;
}

const isoTime = (seconds: number) => new Date(seconds * 1000).toISOString();

/** The [SessionInfo.id] of the request's own session, if it has one. */
export async function currentSessionId(cookies: CookieJar) {
  const sessionId = cookies.get(SESSION_COOKIE);
  return sessionId ? storeKey(sessionId) : undefined;
}

/** [userId]'s sessions, newest first, marking the one [cookies] belong to. */
export async function listSessions(userId: number, cookies: CookieJar): Promise<SessionInfo[]> {
  const currentKey = await currentSessionId(cookies);
  const sessions: SessionInfo[] = [];
  // shortcut: scans every session in the store, fine for a CTF's few thousand; keep a per-user key index beyond that.
  for await (const [key, value] of store.iterator()) {
    const parsed = sessionSchema.safeParse(value);
    if (!parsed.success || parsed.data.user.id !== userId) continue;
    const { createdAt, lastSeenAt, ip, userAgent } = parsed.data;
    sessions.push({
      id: key,
      createdAt: isoTime(createdAt),
      lastSeenAt: isoTime(lastSeenAt),
      ip,
      userAgent,
      current: key === currentKey,
    });
  }
  return sessions.toSorted((a, b) => b.createdAt.localeCompare(a.createdAt));
}

/** Ends every session of [userId] but the one [cookies] belong to, e.g. after a password change. */
export async function revokeOtherSessions(userId: number, cookies: CookieJar) {
  const others = (await listSessions(userId, cookies)).filter((session) => !session.current);
  await Promise.all(others.map((session) => store.delete(session.id)));
}

/** Ends session [id] (a [SessionInfo.id]) if it belongs to [userId]; false when there's no such session of theirs. */
export async function revokeSession(userId: number, id: string): Promise<boolean> {
  const parsed = sessionSchema.safeParse(await store.get(id));
  if (!parsed.success || parsed.data.user.id !== userId) return false;
  return store.delete(id);
}

export async function deleteSession(cookies: CookieJar) {
  const sessionId = cookies.get(SESSION_COOKIE);
  if (sessionId) await store.delete(await storeKey(sessionId));
  cookies.delete(SESSION_COOKIE, { path: '/' });
}
