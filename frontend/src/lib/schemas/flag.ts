import { z } from 'zod';

import { zFlagRequest, zSubmitFlagRequest } from './api.js';
import { trimmed } from './fields.js';

/** The add-flag dialog; posted as JSON (`dataType: 'json'`). */
export const createFlagSchema = zFlagRequest.omit({ sortOrder: true }).extend({
  // The flag itself, or with isRegex a regular expression the api checks compiles (Java's syntax, which differs from
  // JavaScript's in places).
  pattern: zFlagRequest.shape.pattern,
  isCaseSensitive: z.boolean().default(true),
  isRegex: z.boolean().default(false),
});

/** A player's flag guess. */
export const submitFlagSchema = z.object({ flag: trimmed(zSubmitFlagRequest.shape.flag) });

/** What the submit action reports back as the form's message. */
export type SubmitFlagResult = { correct: boolean; alreadySolved: boolean; attemptsLeft: number | null };
