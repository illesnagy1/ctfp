import { z } from 'zod';

import { m } from '#lib/paraglide/messages.js';

import { zChallengeRequest } from './api.js';
import { trimmed } from './fields.js';

const decayFun = zChallengeRequest.shape.decayFun.unwrap();
export const decayFunctions = decayFun.options;

/**
 * The add and edit challenge dialog; posted as JSON (`dataType: 'json'`) for the categories array and typed numbers.
 * Its data is the api's ChallengeRequest as is, so a saved challenge is the edit form's data (zod drops the other keys).
 */
export const challengeSchema = zChallengeRequest
  .extend({
    title: trimmed(zChallengeRequest.shape.title),
    // Blank is none.
    description: zChallengeRequest.shape.description.overwrite((description) => description?.trim() || null),
    author: zChallengeRequest.shape.author.overwrite((author) => author?.trim() || null),
    connectionInfo: zChallengeRequest.shape.connectionInfo.overwrite((info) => info?.trim() || null),
    categories: z.array(z.string().trim().min(1)).overwrite((categories) => [...new Set(categories)]),
    // An absolute time: the dialog converts from the browser's local time, since the server can't know its zone.
    publishAt: zChallengeRequest.shape.publishAt,
    isVisible: z.boolean().default(true),
    baseValue: zChallengeRequest.shape.baseValue.default(100),
    decayFun: decayFun.default('static'),
  })
  // What the annotations can't say; ChallengeService.kt checks it too.
  .superRefine((challenge, ctx) => {
    if (challenge.decayFun === 'static') return;
    for (const path of ['decayValue', 'minValue'] as const)
      if (challenge[path] == null) ctx.addIssue({ code: 'custom', path: [path], message: m.validation_required() });
    if (challenge.minValue != null && challenge.minValue > challenge.baseValue)
      ctx.addIssue({ code: 'custom', path: ['minValue'], message: m.validation_min_value() });
  })
  // A static value has no decay limits, whatever the hidden fields still hold.
  .overwrite((challenge) =>
    challenge.decayFun === 'static' ? { ...challenge, decayValue: null, minValue: null } : challenge,
  );
