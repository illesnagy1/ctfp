import type { ScoreboardEntry } from '#lib/api/index.js';

/**
 * [entry]'s rank in [entries], which come ranked: most points first, then whoever reached them first. Only exact ties
 * share a rank (1, 2, 2, 4, …).
 */
export const rankOf = (entries: ScoreboardEntry[], entry: ScoreboardEntry) =>
  entries.findIndex((e) => e.points === entry.points && e.lastSolveAt === entry.lastSolveAt) + 1;
