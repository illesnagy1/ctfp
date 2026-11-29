import { describe, expect, it, vi } from 'vitest';

import { createSession, listSessions, revokeSession } from './session.js';

// No REDIS_URL: the in-memory store.
vi.mock('$app/env', () => ({ dev: true }));
vi.mock('$app/env/private', () => ({ REDIS_URL: undefined, SESSION_IDLE_MINUTES: 60 }));

const jwt = ['{"alg":"HS256"}', '{}', 'sig'].map((part) => Buffer.from(part).toString('base64url')).join('.');

/** A browser: its own cookie jar. */
function browser() {
  const jar = new Map<string, string>();
  const cookies = {
    get: (name: string) => jar.get(name),
    set: (name: string, value: string) => void jar.set(name, value),
    delete: (name: string) => void jar.delete(name),
  };
  return { cookies };
}

async function logIn(userId: number) {
  const { cookies } = browser();
  const event = {
    cookies,
    getClientAddress: () => '203.0.113.7',
    request: new Request('http://localhost/login', { headers: { 'user-agent': 'test-agent' } }),
  };
  const user = { id: userId, username: `user${userId}`, email: `user${userId}@example.com`, role: 'USER' as const };
  await createSession(event, { token: jwt, user, expiresAt: Date.now() / 1000 + 3600 });
  return cookies;
}

describe('sessions', () => {
  it('lists only the user’s own sessions, marking the current one', async () => {
    const first = await logIn(1);
    await logIn(1);
    await logIn(2);

    const sessions = await listSessions(1, first);
    expect(sessions).toHaveLength(2);
    expect(sessions.filter((s) => s.current)).toHaveLength(1);
    expect(sessions[0]).toMatchObject({ ip: '203.0.113.7', userAgent: 'test-agent' });
    expect(sessions[0]).not.toHaveProperty('token');
  });

  it('only lets the owner revoke a session', async () => {
    const cookies = await logIn(3);
    const [session] = await listSessions(3, cookies);

    expect(await revokeSession(4, session.id)).toBe(false);
    expect(await listSessions(3, cookies)).toHaveLength(1);

    expect(await revokeSession(3, session.id)).toBe(true);
    expect(await listSessions(3, cookies)).toHaveLength(0);
  });
});
