import { describe, expect, it } from 'vitest';
import { changePasswordSchema, loginSchema, safeReturnTo } from '../schemas';

describe('safeReturnTo', () => {
  it.each([
    ['/tickets', '/tickets'],
    ['/tickets/42?tab=sla#top', '/tickets/42?tab=sla#top'],
    [null, '/kanban'],
    ['', '/kanban'],
    ['https://evil.example', '/kanban'],
    ['//evil.example/x', '/kanban'],
    ['/\\evil.example', '/kanban'],
    ['javascript:alert(1)', '/kanban'],
    ['/login?returnTo=/x', '/kanban'],
    ['/change-password', '/kanban'],
  ])('%s -> %s', (input, expected) => {
    expect(safeReturnTo(input)).toBe(expected);
  });
});

describe('loginSchema', () => {
  it('trims the username and enforces backend limits', () => {
    expect(loginSchema.parse({ username: '  owner ', password: 'p' }).username).toBe('owner');
    expect(loginSchema.safeParse({ username: 'a'.repeat(101), password: 'p' }).success).toBe(false);
    expect(loginSchema.safeParse({ username: 'a', password: 'p'.repeat(257) }).success).toBe(false);
  });
});

describe('changePasswordSchema', () => {
  const schema = changePasswordSchema('owner');
  const valid = {
    currentPassword: 'old',
    newPassword: 'twelve chars',
    confirmPassword: 'twelve chars',
  };

  it('accepts a policy-compliant password', () => {
    expect(schema.safeParse(valid).success).toBe(true);
  });

  it('counts code points like the backend', () => {
    const elevenEmoji = '😀'.repeat(11); // 22 UTF-16 units, 11 code points
    const result = schema.safeParse({
      ...valid,
      newPassword: elevenEmoji,
      confirmPassword: elevenEmoji,
    });
    expect(result.success).toBe(false);
  });

  it('rejects a password over 128 characters, containing the username or equal to the current one', () => {
    const long = 'x'.repeat(129);
    expect(schema.safeParse({ ...valid, newPassword: long, confirmPassword: long }).success).toBe(
      false,
    );
    const withName = 'MyOwnerAccount1';
    expect(
      schema.safeParse({ ...valid, newPassword: withName, confirmPassword: withName }).success,
    ).toBe(false);
    expect(
      schema.safeParse({
        currentPassword: 'same password',
        newPassword: 'same password',
        confirmPassword: 'same password',
      }).success,
    ).toBe(false);
  });
});
