import { describe, expect, it } from 'vitest';

import { rankOf } from './scoreboard';

const entry = (userId: number, points: number, lastSolveAt: string | null) => ({
  userId,
  username: `user${userId}`,
  country: null,
  solves: 1,
  points,
  lastSolveAt,
});

describe('rankOf', () => {
  it('shares a rank only on exact ties', () => {
    const entries = [entry(1, 300, 'a'), entry(2, 200, 'b'), entry(3, 200, 'b'), entry(4, 200, 'c'), entry(5, 0, null)];
    expect(entries.map((e) => rankOf(entries, e))).toEqual([1, 2, 2, 4, 5]);
  });
});
