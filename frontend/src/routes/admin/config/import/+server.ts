import { error } from '@sveltejs/kit';

import { status } from '#lib/http.js';
import { apiFetch } from '#lib/server/api.js';
import { problemMessage } from '#lib/server/problem.js';
import { deleteSession } from '#lib/server/session.js';

import type { RequestHandler } from './$types';

/**
 * Passes a multipart upload (an export as `file`, an optional `password`) through to the api without parsing it, so a
 * large archive is never held in memory. Not a form action: those read the whole body as FormData. Needs
 * BODY_SIZE_LIMIT raised (see compose.yml), like file uploads.
 */
export const POST: RequestHandler = async (event) => {
  const contentType = event.request.headers.get('content-type');
  if (!contentType?.startsWith('multipart/form-data') || !event.request.body)
    error(status.BAD_REQUEST, 'Expected a multipart upload');

  // Raw fetch: the typed client can't take a stream as the body (the spec has no multipart schema).
  const response = await apiFetch(event, '/v1/admin/import', {
    method: 'POST',
    body: event.request.body,
    headers: { 'Content-Type': contentType },
    // Required by fetch to send a stream as the body.
    duplex: 'half',
  });
  if (!response.ok) {
    const result: unknown = await response.json().catch(() => undefined);
    error(response.status, problemMessage(result) ?? response.statusText);
  }

  // The import replaced every user, this one included, so the session may point at nobody or somebody else.
  await deleteSession(event.cookies);
  return new Response(null, { status: status.NO_CONTENT });
};
