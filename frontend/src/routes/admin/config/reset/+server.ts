import { error } from '@sveltejs/kit';

import { resetDatabase } from '#lib/api/index.js';
import { status } from '#lib/http.js';
import { apiClient, call } from '#lib/server/api.js';
import { problemMessage } from '#lib/server/problem.js';
import { deleteSession } from '#lib/server/session.js';

import type { RequestHandler } from './$types';

export const POST: RequestHandler = async (event) => {
  const { error: apiError, response } = await call(resetDatabase({ client: apiClient(event) }));
  if (!response.ok) error(response.status, problemMessage(apiError) ?? 'Reset failed');

  // The reset deleted this user too, so the session points at nobody.
  await deleteSession(event.cookies);
  return new Response(null, { status: status.NO_CONTENT });
};
