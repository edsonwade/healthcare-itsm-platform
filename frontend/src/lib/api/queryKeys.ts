/**
 * Central query keys (react-typescript skill): features add their keys here so mutations and
 * server events can invalidate precisely. Keys are tuples, most general segment first.
 */
export const queryKeys = {
  auth: {
    all: ['auth'] as const,
    me: () => [...queryKeys.auth.all, 'me'] as const,
  },
} as const;
