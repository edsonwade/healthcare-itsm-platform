import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterEach, describe, expect, it } from 'vitest';
import { AppProviders } from '@/app/AppProviders';
import { routes } from '@/app/routes';
import { THEME_STORAGE_KEY } from '@/app/theme/theme';
import { axeViolations, THEMES } from '@/test/a11y';

function renderApp(path = '/') {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AppProviders>
      <RouterProvider router={router} />
    </AppProviders>,
  );
  return router;
}

describe('AppShell', () => {
  afterEach(() => {
    window.localStorage.clear();
    delete document.documentElement.dataset.theme;
  });

  it('redirects / to the Kanban home screen (lazy-loaded page)', async () => {
    const router = renderApp('/');
    expect(await screen.findByRole('heading', { level: 1, name: 'Kanban' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/kanban');
  });

  it('renders main navigation with the active page marked', async () => {
    renderApp('/tickets');
    await screen.findByRole('heading', { level: 1, name: 'Tickets' });
    const nav = screen.getByRole('navigation', { name: 'Main' });
    // The logo link and the five entries.
    expect(within(nav).getAllByRole('link')).toHaveLength(6);
    expect(within(nav).getByRole('link', { name: 'Tickets' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(within(nav).getByRole('link', { name: 'Reports' })).not.toHaveAttribute('aria-current');
    const tabs = screen.getByRole('navigation', { name: 'Section' });
    expect(within(tabs).getByRole('link', { name: 'List' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(within(tabs).getByRole('link', { name: 'Kanban' })).toHaveAttribute('href', '/kanban');
  });

  it('keeps Tickets marked on the Kanban view', async () => {
    renderApp('/kanban');
    await screen.findByRole('heading', { level: 1, name: 'Kanban' });
    const nav = screen.getByRole('navigation', { name: 'Main' });
    expect(within(nav).getByRole('link', { name: 'Tickets' })).toHaveAttribute(
      'aria-current',
      'page',
    );
  });

  it('navigates with the sidebar links', async () => {
    const user = userEvent.setup();
    const router = renderApp('/kanban');
    await screen.findByRole('heading', { level: 1, name: 'Kanban' });
    await user.click(screen.getByRole('link', { name: 'Reports' }));
    expect(await screen.findByRole('heading', { level: 1, name: 'Dashboard' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/dashboard');
  });

  it('offers a skip link to the main content', async () => {
    renderApp('/kanban');
    await screen.findByRole('heading', { level: 1, name: 'Kanban' });
    expect(screen.getByRole('link', { name: 'Skip to main content' })).toHaveAttribute(
      'href',
      '#main-content',
    );
    expect(screen.getByRole('main')).toHaveAttribute('id', 'main-content');
  });

  it('collapses and expands the sidebar', async () => {
    const user = userEvent.setup();
    renderApp('/kanban');
    await screen.findByRole('heading', { level: 1, name: 'Kanban' });
    const toggle = screen.getByRole('button', { name: 'Hide navigation' });
    expect(toggle).toHaveAttribute('aria-expanded', 'true');

    await user.click(toggle);
    expect(screen.queryByRole('navigation', { name: 'Main' })).not.toBeInTheDocument();
    const show = screen.getByRole('button', { name: 'Show navigation' });
    expect(show).toHaveAttribute('aria-expanded', 'false');

    await user.click(show);
    expect(screen.getByRole('navigation', { name: 'Main' })).toBeInTheDocument();
  });

  it('opens Quick register with the N shortcut, but not while typing', async () => {
    const user = userEvent.setup();
    const router = renderApp('/kanban');
    await screen.findByRole('heading', { level: 1, name: 'Kanban' });

    await user.type(screen.getByRole('searchbox', { name: 'Search tickets' }), 'n');
    expect(router.state.location.pathname).toBe('/kanban');

    await user.click(screen.getByRole('heading', { level: 1, name: 'Kanban' }));
    await user.keyboard('n');
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Register ticket' }),
    ).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/tickets/new');
  });

  it('opens Quick register from the primary button', async () => {
    const user = userEvent.setup();
    const router = renderApp('/kanban');
    await screen.findByRole('heading', { level: 1, name: 'Kanban' });
    const button = screen.getByRole('button', { name: 'Quick register' });
    expect(button).toHaveAttribute('aria-keyshortcuts', 'N');
    await user.click(button);
    await waitFor(() => expect(router.state.location.pathname).toBe('/tickets/new'));
  });

  it('submits the global search to the search page', async () => {
    const user = userEvent.setup();
    const router = renderApp('/kanban');
    await screen.findByRole('heading', { level: 1, name: 'Kanban' });
    await user.type(screen.getByRole('searchbox', { name: 'Search tickets' }), 'vpn down{Enter}');
    await waitFor(() => expect(router.state.location.pathname).toBe('/search'));
    expect(router.state.location.search).toBe('?q=vpn%20down');
  });

  it('switches theme, sets data-theme and remembers the choice', async () => {
    const user = userEvent.setup();
    renderApp('/kanban');
    await screen.findByRole('heading', { level: 1, name: 'Kanban' });
    // jsdom has no matchMedia: the OS preference resolves to day.
    await user.click(screen.getByRole('button', { name: 'Switch to night theme' }));
    expect(document.documentElement.dataset.theme).toBe('night');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('night');

    await user.click(screen.getByRole('button', { name: 'Switch to day theme' }));
    expect(document.documentElement.dataset.theme).toBe('day');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('day');
  });

  it('shows a not-found page for unknown URLs', async () => {
    renderApp('/no-such-page');
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Page not found' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Go to the Kanban board' })).toBeInTheDocument();
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    document.documentElement.dataset.theme = theme;
    renderApp('/kanban');
    await screen.findByRole('heading', { level: 1, name: 'Kanban' });
    expect(await axeViolations(document.body)).toEqual([]);
  });
});
