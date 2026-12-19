import { render } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { AppProviders } from '@/app/AppProviders';
import { routes } from '@/app/routes';

/** Renders the real route table at `path` with the app providers; returns the router. */
export function renderApp(path = '/') {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  const result = render(
    // jsdom cannot do the default full-page redirect; the route guards handle sign-in.
    <AppProviders onUnauthorized={() => undefined}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
  return { router, ...result };
}

/** Current router URL as path + search, for assertions. */
export function currentUrl(router: ReturnType<typeof createMemoryRouter>): string {
  return `${router.state.location.pathname}${router.state.location.search}`;
}
