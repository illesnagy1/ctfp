import { superValidate } from 'sveltekit-superforms';
import { zod4 } from 'sveltekit-superforms/adapters';
import { describe, expect, it } from 'vitest';

import { changePasswordSchema, registerSchema, resetPasswordSchema } from './auth';
import { challengeSchema } from './challenge';
import { createFlagSchema } from './flag';
import { idsSchema } from './ids';
import { adaptSettings, settingsSchema, settingsUiSchema } from './settings';
import { createUserSchema, editUserSchema, setBannedSchema } from './user';

const issuePaths = (result: { success: boolean; error?: { issues: { path: PropertyKey[] }[] } }) =>
  result.error?.issues.map((issue) => issue.path.join('.')) ?? [];

describe('changePasswordSchema', () => {
  const valid = { currentPassword: 'correct-horse', newPassword: 'battery-staple', confirmPassword: 'battery-staple' };

  it('accepts the current password and a matching new one', () => {
    expect(changePasswordSchema.safeParse(valid).success).toBe(true);
  });

  it('reports a mismatch on the confirmation and a short new password', () => {
    expect(issuePaths(changePasswordSchema.safeParse({ ...valid, confirmPassword: 'other' }))).toEqual([
      'confirmPassword',
    ]);
    expect(issuePaths(changePasswordSchema.safeParse({ ...valid, newPassword: 'x', confirmPassword: 'x' }))).toEqual([
      'newPassword',
    ]);
  });
});

describe('resetPasswordSchema', () => {
  const valid = { token: 'abc', password: 'new-battery-staple', confirmPassword: 'new-battery-staple' };

  it('accepts a token and matching passwords', () => {
    expect(resetPasswordSchema.safeParse(valid).success).toBe(true);
  });

  it('needs the token and matching passwords', () => {
    expect(issuePaths(resetPasswordSchema.safeParse({ ...valid, token: '' }))).toEqual(['token']);
    expect(issuePaths(resetPasswordSchema.safeParse({ ...valid, confirmPassword: 'other' }))).toEqual([
      'confirmPassword',
    ]);
  });
});

describe('registerSchema', () => {
  const valid = {
    username: 'player.one',
    email: 'player@example.com',
    password: 'correct-horse',
    confirmPassword: 'correct-horse',
    registrationCode: '',
  };

  it('accepts a valid registration', () => {
    expect(registerSchema.safeParse(valid).success).toBe(true);
  });

  it('reports a password mismatch on the confirmation field', () => {
    expect(issuePaths(registerSchema.safeParse({ ...valid, confirmPassword: 'other-horse' }))).toEqual([
      'confirmPassword',
    ]);
  });

  it.each([
    ['username', 'ab'],
    ['username', 'has space'],
    ['email', 'not-an-email'],
    ['password', 'short'],
  ])('rejects an invalid %s', (field, value) => {
    expect(
      issuePaths(registerSchema.safeParse({ ...valid, [field]: value, confirmPassword: valid.password })),
    ).toContain(field);
  });
});

describe('challengeSchema', () => {
  const valid = {
    title: '  Warmup  ',
    description: '',
    categories: ['web', 'web', 'crypto'],
    publishAt: '2026-10-27T09:00:00.000Z',
    maxAttempts: 0,
    timeLimit: 3600,
    isVisible: true,
  };

  // Bound form fields need real defaults; a `.transform()` leaves them undefined.
  it('has superforms defaults for every field', async () => {
    const { data } = await superValidate(zod4(challengeSchema));
    expect(Object.values(data)).not.toContain(undefined);
    expect(data.categories).toEqual([]);
    expect(data).toMatchObject({ baseValue: 100, decayFun: 'static' });
  });

  it('takes a saved challenge as the edit form data, keeping only the request fields', async () => {
    const saved = {
      id: 1,
      title: 'Warmup',
      description: null,
      isVisible: true,
      publishAt: '2026-10-27T09:00:00Z',
      maxAttempts: 0,
      categories: ['web'],
      timeLimit: 0,
      baseValue: 50,
      decayValue: null,
      minValue: null,
      decayFun: 'static' as const,
      createdAt: '2026-10-27T09:00:00Z',
    };
    const form = await superValidate(saved, zod4(challengeSchema));
    expect(form.valid).toBe(true);
    expect(form.data).not.toHaveProperty('id');
    expect(form.data).toMatchObject({ description: null, baseValue: 50, decayValue: null });
  });

  it('blanks become none, and a static value drops its decay limits', () => {
    const result = challengeSchema.parse({
      ...valid,
      description: '  ',
      decayFun: 'static',
      decayValue: 5,
      minValue: 1,
    });
    expect(result).toMatchObject({ description: null, decayValue: null, minValue: null });
  });

  it('requires the decay limits when the value decays', () => {
    expect(issuePaths(challengeSchema.safeParse({ ...valid, decayFun: 'linear' }))).toEqual(['decayValue', 'minValue']);
  });

  it('only checks the minimum against the value when the value decays', () => {
    const scoring = { ...valid, baseValue: 50, decayValue: 5, minValue: 80 };
    expect(challengeSchema.safeParse({ ...scoring, decayFun: 'static' }).success).toBe(true);
    expect(issuePaths(challengeSchema.safeParse({ ...scoring, decayFun: 'linear' }))).toEqual(['minValue']);
  });

  it('trims the title and drops duplicate categories', () => {
    const result = challengeSchema.parse(valid);
    expect(result.title).toBe('Warmup');
    expect(result.categories).toEqual(['web', 'crypto']);
  });

  it.each([
    ['title', '   '],
    ['publishAt', '2026-10-27T09:00'],
    ['maxAttempts', -1],
    ['timeLimit', 1.5],
  ])('rejects an invalid %s', (field, value) => {
    expect(issuePaths(challengeSchema.safeParse({ ...valid, [field]: value }))).toContain(field);
  });
});

describe('action payloads', () => {
  it('parses comma-separated ids', () => {
    expect(idsSchema.parse({ ids: '1,2,3' }).ids).toEqual([1, 2, 3]);
    expect(idsSchema.safeParse({ ids: '1,x' }).success).toBe(false);
  });

  it('parses the banned flag', () => {
    expect(setBannedSchema.parse({ banned: 'true' }).banned).toBe(true);
    expect(setBannedSchema.parse({ banned: 'false' }).banned).toBe(false);
  });

  it('defaults new users to verified, visible players', () => {
    const user = createUserSchema.parse({ username: 'player', email: 'p@example.com', password: 'correct-horse' });
    expect(user).toMatchObject({ role: 'USER', isVerified: true, isHidden: false });
  });
});

describe('createFlagSchema', () => {
  it('has superforms defaults for every field', async () => {
    const { data } = await superValidate(zod4(createFlagSchema));
    expect(data).toEqual({ pattern: '', isCaseSensitive: true, isRegex: false });
  });
});

describe('settingsSchema', () => {
  const valid = { ctfName: 'CTFP', registrationOpen: true, maxTeamSize: 4 };

  it("keeps the api's limits from the generated JSON Schema", () => {
    expect(settingsSchema.safeParse(valid).success).toBe(true);
    expect(issuePaths(settingsSchema.safeParse({ ...valid, ctfName: '' }))).toEqual(['ctfName']);
    expect(issuePaths(settingsSchema.safeParse({ ...valid, ctfName: 'x'.repeat(65) }))).toEqual(['ctfName']);
    expect(issuePaths(settingsSchema.safeParse({ ...valid, maxTeamSize: 0 }))).toEqual(['maxTeamSize']);
    expect(issuePaths(settingsSchema.safeParse({ ...valid, maxTeamSize: 1.5 }))).toEqual(['maxTeamSize']);
    expect(settingsSchema.safeParse({ ...valid, ctfDescription: null }).success).toBe(true);
    expect(issuePaths(settingsSchema.safeParse({ ...valid, ctfDescription: 'x'.repeat(301) }))).toEqual([
      'ctfDescription',
    ]);
  });

  it('takes the CTF times as UTC date-times or empty', () => {
    const times = { startsAt: '2026-12-01T18:00:00Z', endsAt: '2026-12-03T18:00:00Z', freezeAt: null };
    expect(settingsSchema.safeParse({ ...valid, ...times }).success).toBe(true);
    expect(issuePaths(settingsSchema.safeParse({ ...valid, startsAt: 'tomorrow' }))).toEqual(['startsAt']);
  });

  it('gives the form each nullable setting as one plain field', () => {
    const { schema, validator } = adaptSettings();
    expect(schema.properties?.ctfDescription).toMatchObject({ type: ['string', 'null'], maxLength: 300 });
    expect(schema.properties?.startsAt).toMatchObject({ type: ['string', 'null'], format: 'date-time' });
    expect(JSON.stringify(schema)).not.toContain('anyOf');
    // Still validated by the nullable zod schemas: null (saved), left out (emptied) and a value all pass.
    const validate = validator().validateFormValue;
    for (const ctfDescription of [null, undefined, 'About it']) {
      expect(validate(schema, { ...valid, ctfDescription }).errors).toBeUndefined();
    }
    expect(validate(schema, { ...valid, ctfDescription: 'x'.repeat(301) }).errors).toBeDefined();
  });

  it('labels every setting', () => {
    const ui = settingsUiSchema();
    expect(Object.keys(ui)).toEqual([
      'ctfName',
      'ctfDescription',
      'rules',
      'registrationOpen',
      'maxTeamSize',
      'startsAt',
      'endsAt',
      'freezeAt',
    ]);
    expect(ui).toMatchObject({
      maxTeamSize: { 'ui:options': { title: 'Max team size' } },
      ctfDescription: { 'ui:components': { textWidget: 'textareaWidget' } },
    });
  });
});

describe('editUserSchema', () => {
  const valid = { username: 'player', email: 'p@example.com', country: '', website: '' };

  it('allows an empty country and website', () => {
    expect(editUserSchema.safeParse(valid).success).toBe(true);
  });

  it('upper-cases the country code and trims the website', () => {
    const result = editUserSchema.parse({ ...valid, country: ' hu ', website: ' https://example.com ' });
    expect(result).toMatchObject({ country: 'HU', website: 'https://example.com' });
  });

  it('adds https:// to a website without a scheme', () => {
    expect(editUserSchema.parse({ ...valid, website: 'example.com' })).toMatchObject({
      website: 'https://example.com',
    });
  });

  it.each([
    ['country', 'HUN'],
    ['country', 'H1'],
    ['website', 'ftp://example.com'],
    ['website', 'javascript:alert(1)'],
  ])('rejects an invalid %s', (field, value) => {
    // Every failing check is an issue (HUN is too long and misses the pattern); forms show the first.
    expect(new Set(issuePaths(editUserSchema.safeParse({ ...valid, [field]: value })))).toEqual(new Set([field]));
  });
});

const messages = (result: { error?: { issues: { message: string }[] } }) =>
  result.error?.issues.map((issue) => issue.message) ?? [];

describe('messages', () => {
  it("translates the generated schemas' issues", () => {
    const valid = { username: 'player', email: 'p@example.com', country: '', website: '' };
    expect(messages(editUserSchema.safeParse({ ...valid, username: 'a b' }))).toEqual([
      '3–64 characters: letters, numbers, ".", "_" or "-"',
    ]);
    expect(messages(editUserSchema.safeParse({ ...valid, email: 'nope' }))).toEqual(['Enter a valid email address']);
    expect(messages(challengeSchema.safeParse({ title: '' }))).toContain('Required');
    expect(
      messages(registerSchema.safeParse({ username: 'player', email: 'p@example.com', password: 'short' })),
    ).toContain('At least 8 characters');
  });
});
