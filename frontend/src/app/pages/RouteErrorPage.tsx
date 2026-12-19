import { isRouteErrorResponse, useRouteError } from 'react-router';
import { ErrorState } from '@/components/common';
import { isApiError } from '@/lib/api/apiError';

function describe(error: unknown): string {
  if (isApiError(error)) return error.detail ?? error.title;
  if (isRouteErrorResponse(error)) return `${error.status} ${error.statusText}`;
  return 'An unexpected error stopped this page. Reload it to try again.';
}

/** Route-level error boundary (FRONTEND_ARCHITECTURE.md 7): never hide errors silently. */
export function RouteErrorPage() {
  const error = useRouteError();
  return (
    <main className="mx-auto flex min-h-[60vh] max-w-xl items-center p-6">
      <ErrorState
        className="w-full"
        title="This page could not be shown"
        description={describe(error)}
        retryLabel="Reload page"
        onRetry={() => window.location.reload()}
      />
    </main>
  );
}
