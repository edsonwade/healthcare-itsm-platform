import { createBrowserRouter, RouterProvider } from 'react-router';
import { AppProviders } from '@/app/AppProviders';
import { routes } from '@/app/routes';

const router = createBrowserRouter(routes);

/** After a failed refresh: client-side navigation to sign-in, preserving the return URL. */
function redirectToSignIn(): void {
  const { pathname, search, hash } = router.state.location;
  if (pathname === '/login') return;
  void router.navigate(`/login?returnTo=${encodeURIComponent(`${pathname}${search}${hash}`)}`, {
    replace: true,
  });
}

/** Application root: providers + data router. */
export function App() {
  return (
    <AppProviders onUnauthorized={redirectToSignIn}>
      <RouterProvider router={router} />
    </AppProviders>
  );
}
