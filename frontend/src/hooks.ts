import type { Reroute } from '@sveltejs/kit/hooks';
import { z } from 'zod';

import { deLocalizeUrl } from '#lib/paraglide/runtime.js';

// The CSP has no 'unsafe-eval': without this, zod's first object parse probes `new Function`, which the browser reports
// as a CSP violation even though zod catches it. Set here, as hooks load before any schema parses.
z.config({ jitless: true });

export const reroute: Reroute = (request) => deLocalizeUrl(request.url).pathname;
