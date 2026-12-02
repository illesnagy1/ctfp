import { getSettings } from '#lib/api/index.js';
import { apiClient } from '#lib/server/api.js';
import { TIME_ZONE_COOKIE, isTimeZone } from '#lib/time.js';

import type { LayoutServerLoad } from './$types';

export const load: LayoutServerLoad = async (event) => {
  const timeZone = event.cookies.get(TIME_ZONE_COOKIE);
  // Public; with the api down this has no data and the page keeps the default name.
  const { data: settings } = await getSettings({ client: apiClient(event) });
  return {
    user: event.locals.user,
    timeZone: isTimeZone(timeZone) ? timeZone : undefined,
    ctfName: settings?.ctfName ?? 'CTFP',
    ctfDescription: settings?.ctfDescription?.trim() || undefined,
  };
};
