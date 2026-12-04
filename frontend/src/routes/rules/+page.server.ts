import { error } from '@sveltejs/kit';

import { getSettings } from '#lib/api/index.js';
import { apiClient, call } from '#lib/server/api.js';
import { renderMarkdown } from '#lib/server/markdown.js';
import { problemMessage } from '#lib/server/problem.js';

import type { PageServerLoad } from './$types';

export const load: PageServerLoad = async (event) => {
  const { data, error: apiError, response } = await call(getSettings({ client: apiClient(event) }));
  if (apiError) error(response.status, problemMessage(apiError));

  const rules = data.rules?.trim();
  return { rulesHtml: rules ? await renderMarkdown(rules) : undefined };
};
