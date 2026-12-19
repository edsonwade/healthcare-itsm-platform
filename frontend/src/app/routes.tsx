import { Navigate, type RouteObject } from 'react-router';
import { AppShell } from './layout/AppShell';
import { RouteErrorPage } from './pages/RouteErrorPage';

/*
 * Route table (FRONTEND_ARCHITECTURE.md 3). Every page is lazy-loaded so each feature ships in
 * its own chunk. Feature tasks replace the placeholder import of their route. The RequireAuth
 * guard and the sign-in page are added by TASK-016.
 */

const placeholder = async () => ({
  Component: (await import('./pages/PlaceholderPage')).PlaceholderPage,
});

const page = (path: string, title: string): RouteObject => ({
  path,
  handle: { title },
  lazy: placeholder,
});

export const routes: RouteObject[] = [
  {
    path: '/login',
    handle: { title: 'Sign in' },
    lazy: placeholder,
    errorElement: <RouteErrorPage />,
  },
  {
    path: '/',
    element: <AppShell />,
    errorElement: <RouteErrorPage />,
    children: [
      { index: true, element: <Navigate to="/kanban" replace /> },
      page('kanban', 'Kanban'),
      page('dashboard', 'Dashboard'),
      page('tickets', 'Tickets'),
      page('tickets/new', 'Register ticket'),
      page('tickets/reopened', 'Reopened tickets'),
      page('tickets/:id', 'Ticket'),
      page('knowledge', 'Knowledge base'),
      page('knowledge/:id', 'Article'),
      page('search', 'Search'),
      page('analytics', 'Analytics'),
      page('settings/*', 'Settings'),
      page('import', 'Import / export'),
      {
        path: '*',
        lazy: async () => ({ Component: (await import('./pages/NotFoundPage')).NotFoundPage }),
      },
    ],
  },
];
