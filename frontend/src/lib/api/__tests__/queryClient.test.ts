import { describe, expect, it } from 'vitest';
import { ApiError } from '@/lib/api/apiError';
import { createQueryClient, shouldRetry } from '@/lib/api/queryClient';
import { queryKeys } from '@/lib/api/queryKeys';

describe('query client', () => {
  it('never retries client errors (4xx)', () => {
    expect(shouldRetry(0, new ApiError({ status: 404, title: 'Not Found' }))).toBe(false);
    expect(shouldRetry(0, new ApiError({ status: 401, title: 'Unauthorized' }))).toBe(false);
  });

  it('retries server and network errors at most twice', () => {
    const serverError = new ApiError({ status: 503, title: 'Unavailable' });
    const network = new ApiError({ status: 0, title: 'Network error' });
    expect(shouldRetry(0, serverError)).toBe(true);
    expect(shouldRetry(1, network)).toBe(true);
    expect(shouldRetry(2, serverError)).toBe(false);
  });

  it('applies the retry policy and disables mutation retries by default', () => {
    const client = createQueryClient();
    expect(client.getDefaultOptions().queries?.retry).toBe(shouldRetry);
    expect(client.getDefaultOptions().mutations?.retry).toBe(false);
  });

  it('builds hierarchical query keys', () => {
    expect(queryKeys.auth.me()).toEqual(['auth', 'me']);
    expect(queryKeys.auth.me().slice(0, 1)).toEqual(queryKeys.auth.all);
  });
});
