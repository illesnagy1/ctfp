import type { ChallengeResponse } from '#lib/api/index.js';
import { m } from '#lib/paraglide/messages.js';
import type { decayFunctions } from '#lib/schemas/challenge.js';

type Decay = (typeof decayFunctions)[number];

/** The decay function's name in the current locale; call it where it renders. */
export function decayLabel(decay: Decay) {
  return {
    static: m.challenge_decay_static,
    linear: m.challenge_decay_linear,
    logarithmic: m.challenge_decay_logarithmic,
    parabolic: m.challenge_decay_parabolic,
  }[decay]();
}

/** E.g. "100 points" or "100 → 10 points, linear, −5 per solve". */
export function scoringLabel(challenge: ChallengeResponse) {
  if (challenge.decayFun === 'static') return m.challenge_details_scoring_static({ value: challenge.baseValue });
  return m.challenge_details_scoring_decaying({
    value: challenge.baseValue,
    min: challenge.minValue ?? 0,
    decay: challenge.decayValue ?? 0,
    function: decayLabel(challenge.decayFun),
  });
}
