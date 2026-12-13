import { describe, expect, it } from 'vitest';
import { cn } from '@/lib/utils';

describe('cn', () => {
  it('joins conditional classes and drops falsy values', () => {
    const hidden = false;
    expect(cn('p-2', hidden && 'hidden', 'text-sm')).toBe('p-2 text-sm');
  });

  it('lets the last conflicting Tailwind utility win', () => {
    expect(cn('p-2', 'p-4')).toBe('p-4');
  });
});
