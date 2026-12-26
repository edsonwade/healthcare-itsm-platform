import { Navigate, Outlet, type RouteObject } from 'react-router';
import { AuthProvider } from '@/features/auth/AuthProvider';
import { RequireAuth } from '@/features/auth/components/RequireAuth';
import { AppShell } from './layout/AppShell';
import { RouteErrorPage } from './pages/RouteErrorPage';

/*
 * Route table (FRONTEND_ARCHITECTURE.md 3). Every page is lazy-loaded so each feature ships in
 * its own chunk. Feature tasks replace the placeholder import of their route.
 *
 * Auth (ADR-019, TASK-016): AuthProvider runs the silent refresh once for the whole tree;
 * /login is public; /change-password needs a session (also while the forced change is
 * pending); everything under the shell needs a session with no pending password change.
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
    element: (
      <AuthProvider>
        <Outlet />
      </AuthProvider>
    ),
    errorElement: <RouteErrorPage />,
    // Shown while the first lazy page loads; empty on purpose, it lasts an instant.
    hydrateFallbackElement: <></>,
    children: [
      {
        path: '/login',
        lazy: async () => ({
          Component: (await import('@/features/auth/pages/LoginPage')).LoginPage,
        }),
      },
      {
        path: '/change-password',
        lazy: async () => {
          const { ChangePasswordPage } = await import('@/features/auth/pages/ChangePasswordPage');
          return {
            Component: () => (
              <RequireAuth allowPendingPasswordChange>
                <ChangePasswordPage />
              </RequireAuth>
            ),
          };
        },
      },
      {
        path: '/',
        element: (
          <RequireAuth>
            <AppShell />
          </RequireAuth>
        ),
        children: shellChildren(),
      },
    ],
  },
];

function shellChildren(): RouteObject[] {
  return [
    { index: true, element: <Navigate to="/kanban" replace /> },
    // Kanban, the home screen (TASK-029).
    {
      path: 'kanban',
      handle: { title: 'Kanban' },
      lazy: async () => ({
        Component: (await import('@/features/kanban/pages/KanbanPage')).KanbanPage,
      }),
    },
    {
      path: 'dashboard',
      handle: { title: 'Dashboard' },
      lazy: async () => ({
        Component: (await import('@/features/dashboard/pages/DashboardPage')).DashboardPage,
      }),
    },
    // Tickets (TASK-023).
    {
      path: 'tickets',
      handle: { title: 'Tickets' },
      lazy: async () => ({
        Component: (await import('@/features/tickets/pages/TicketListPage')).TicketListPage,
      }),
    },
    {
      path: 'tickets/new',
      handle: { title: 'Register ticket' },
      lazy: async () => ({
        Component: (await import('@/features/tickets/pages/TicketRegisterPage')).TicketRegisterPage,
      }),
    },
    // Reopened tickets (TASK-036): every ticket ever reopened, whatever its status is now.
    {
      path: 'tickets/reopened',
      handle: { title: 'Reopened tickets' },
      lazy: async () => ({
        Component: (await import('@/features/resolutions/pages/ReopenedTicketsPage'))
          .ReopenedTicketsPage,
      }),
    },
    {
      path: 'tickets/:id',
      handle: { title: 'Ticket' },
      lazy: async () => ({
        Component: (await import('@/features/tickets/pages/TicketDetailPage')).TicketDetailPage,
      }),
    },
    {
      path: 'tickets/:id/edit',
      handle: { title: 'Edit ticket' },
      lazy: async () => ({
        Component: (await import('@/features/tickets/pages/TicketEditPage')).TicketEditPage,
      }),
    },
    // Knowledge base (TASK-038).
    {
      path: 'knowledge',
      handle: { title: 'Knowledge base' },
      lazy: async () => ({
        Component: (await import('@/features/knowledge/pages/ArticleListPage')).ArticleListPage,
      }),
    },
    {
      path: 'knowledge/new',
      handle: { title: 'New article' },
      lazy: async () => ({
        Component: (await import('@/features/knowledge/pages/ArticleEditorPage')).ArticleEditorPage,
      }),
    },
    {
      path: 'knowledge/:id',
      handle: { title: 'Article' },
      lazy: async () => ({
        Component: (await import('@/features/knowledge/pages/ArticleDetailPage')).ArticleDetailPage,
      }),
    },
    {
      path: 'knowledge/:id/edit',
      handle: { title: 'Edit article' },
      lazy: async () => ({
        Component: (await import('@/features/knowledge/pages/ArticleEditorPage')).ArticleEditorPage,
      }),
    },
    // Advanced search (TASK-040); the top bar search leads here with `?q=`.
    {
      path: 'search',
      handle: { title: 'Search' },
      lazy: async () => ({
        Component: (await import('@/features/search/pages/AdvancedSearchPage')).AdvancedSearchPage,
      }),
    },
    // Performance & productivity (TASK-044).
    {
      path: 'analytics',
      handle: { title: 'Analytics' },
      lazy: async () => ({
        Component: (await import('@/features/analytics/pages/PerformancePage')).PerformancePage,
      }),
    },
    // SLA settings (TASK-028); the rest of /settings is still a placeholder.
    { path: 'settings/sla', element: <Navigate to="/settings/sla/policies" replace /> },
    {
      path: 'settings/sla/policies',
      handle: { title: 'SLA policies' },
      lazy: async () => ({
        Component: (await import('@/features/sla/pages/SlaPoliciesPage')).SlaPoliciesPage,
      }),
    },
    {
      path: 'settings/sla/calendars',
      handle: { title: 'Business calendars' },
      lazy: async () => ({
        Component: (await import('@/features/sla/pages/SlaCalendarsPage')).SlaCalendarsPage,
      }),
    },
    page('settings/*', 'Settings'),
    // Import wizard and export dialog (TASK-046).
    {
      path: 'import',
      handle: { title: 'Import / export' },
      lazy: async () => ({
        Component: (await import('@/features/importexport/pages/ImportExportPage'))
          .ImportExportPage,
      }),
    },
    {
      path: '*',
      lazy: async () => ({ Component: (await import('./pages/NotFoundPage')).NotFoundPage }),
    },
  ];
}
