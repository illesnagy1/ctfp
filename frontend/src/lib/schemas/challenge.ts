import { z } from 'zod';

import { m } from '#lib/paraglide/messages.js';

import { zChallengeRequest } from './api.js';
import { trimmed } from './fields.js';

const decayFun = zChallengeRequest.shape.decayFun.unwrap();
export const decayFunctions = decayFun.options;

/** A limit the dialog fills in, where the api takes null for none. */
const count = (schema: typeof zChallengeRequest.shape.decayValue) => schema.unwrap().unwrap();

/** The add-challenge dialog; posted as JSON (`dataType: 'json'`) for the categories array and typed numbers. */
export const createChallengeSchema = zChallengeRequest
  .extend({
    title: trimmed(zChallengeRequest.shape.title),
    // Empty for none.
    description: z.string().trim(),
    categories: z.array(z.string().trim().min(1)).overwrite((categories) => [...new Set(categories)]),
    // An absolute time: the dialog converts from the browser's local time, since the server can't know its zone.
    publishAt: zChallengeRequest.shape.publishAt,
    isVisible: z.boolean().default(true),
    baseValue: zChallengeRequest.shape.baseValue.default(100),
    decayFun: decayFun.default('static'),
    // Only used when the value decays; sent as null for static values.
    decayValue: count(zChallengeRequest.shape.decayValue).default(10),
    minValue: count(zChallengeRequest.shape.minValue).default(10),
  })
  // What the annotations can't say; ChallengeService.kt checks it too.
  .refine((challenge) => challenge.decayFun === 'static' || challenge.minValue <= challenge.baseValue, {
    path: ['minValue'],
    error: () => m.validation_min_value(),
  });
