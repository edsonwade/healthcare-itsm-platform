import { QueryClient } from '@tanstack/react-query';
import { isApiError } from './apiError';

const MAX_RETRIES = 2;

/** Retries transient failures (network, 5xx) but never client errors (4xx). */
export function shouldRetry(failureCount: number, error: unknown): boolean {
  if (isApiError(error) && error.isClientError) return false;
  return failureCount < MAX_RETRIES;
}

/** The app's single QueryClient (server state lives only in TanStack Query). */
export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        retry: shouldRetry,
        refetchOnWindowFocus: true,
      },
      mutations: {
        retry: false,
      },
    },
  });
}
