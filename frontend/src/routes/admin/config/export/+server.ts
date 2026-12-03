import { error } from '@sveltejs/kit';

import { exportData } from '#lib/api/index.js';
import { apiClient, call } from '#lib/server/api.js';
import { problemMessage } from '#lib/server/problem.js';

import type { RequestHandler } from './$types';

// POST only: the password is in the body, not a URL. Streams the ZIP through, so a large export is never held in memory.
export const POST: RequestHandler = async (event) => {
  const form = await event.request.formData();
  const password = form.get('password');

  const { error: apiError, response } = await call(
    exportData({
      client: apiClient(event),
      body: { password: typeof password === 'string' && password ? password : undefined },
      parseAs: 'stream',
    }),
  );
  if (!response.ok) error(response.status, problemMessage(apiError) ?? response.statusText);

  const headers = new Headers();
  for (const name of ['content-type', 'content-length', 'content-disposition']) {
    const value = response.headers.get(name);
    if (value) headers.set(name, value);
  }
  return new Response(response.body, { headers });
};
