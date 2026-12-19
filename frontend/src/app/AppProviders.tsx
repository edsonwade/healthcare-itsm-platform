import { QueryClientProvider, type QueryClient } from '@tanstack/react-query';
import { useEffect, useState, type ReactNode } from 'react';
import { createQueryClient } from '@/lib/api/queryClient';
import { resetUnauthorizedHandler, setUnauthorizedHandler } from '@/lib/api/http';

export type AppProvidersProps = {
  children: ReactNode;
  /** Tests pass their own client; the app creates one per mount. */
  queryClient?: QueryClient;
  /**
   * Client-side navigation to sign-in after a failed refresh, preserving the return URL.
   * Defaults to the http module's full-page redirect.
   */
  onUnauthorized?: () => void;
};

/** Cross-cutting providers: server state (TanStack Query) and the 401 handler. */
export function AppProviders({ children, queryClient, onUnauthorized }: AppProvidersProps) {
  const [client] = useState(() => queryClient ?? createQueryClient());

  useEffect(() => {
    if (onUnauthorized === undefined) return undefined;
    setUnauthorizedHandler(() => {
      client.clear(); // drop cached server data of the ended session
      onUnauthorized();
    });
    return resetUnauthorizedHandler;
  }, [client, onUnauthorized]);

  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}
