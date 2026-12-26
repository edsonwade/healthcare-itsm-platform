import { act, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, describe, expect, it } from 'vitest';
import { http } from '@/lib/api/http';
import { clearAccessToken, getAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations } from '@/test/a11y';
import {
  anonymousHandlers,
  signedInHandlers,
  testUser,
  tokenResponse,
} from '@/test/msw/authHandlers';
import { api, server } from '@/test/msw/server';
import { currentUrl, renderApp } from '@/test/renderApp';

const pendingUser = { ...testUser, passwordChangeRequired: true };

async function signInAs(user: ReturnType<typeof userEvent.setup>, password = 'any-password') {
  await user.type(await screen.findByLabelText('Username'), 'owner');
  await user.type(screen.getByLabelText('Password'), password);
  await user.click(screen.getByRole('button', { name: 'Sign in' }));
}

function expectNoTokenInBrowserStorage() {
  expect(window.localStorage.length).toBe(0);
  expect(window.sessionStorage.length).toBe(0);
  expect(document.cookie).toBe('');
  // jsdom has no IndexedDB; the app never references it (no persistence layer for tokens).
  expect('indexedDB' in window).toBe(false);
}

describe('auth feature', () => {
  afterEach(() => {
    clearAccessToken();
    window.localStorage.clear();
  });

  describe('guard and silent refresh', () => {
    it('restores the session on load with the refresh cookie (silent refresh)', async () => {
      const { router } = renderApp('/tickets');
      expect(await screen.findByRole('heading', { level: 1, name: 'Tickets' })).toBeInTheDocument();
      expect(currentUrl(router)).toBe('/tickets');
      expect(screen.getByText('Test Owner')).toBeInTheDocument();
      expect(getAccessToken()).not.toBeNull();
      expectNoTokenInBrowserStorage();
    });

    it('sends anonymous users to sign-in, preserving the return URL', async () => {
      server.use(...anonymousHandlers());
      const { router } = renderApp('/tickets?status=NEW#top');
      expect(await screen.findByRole('heading', { level: 1, name: 'Sign in' })).toBeInTheDocument();
      expect(currentUrl(router)).toBe('/login?returnTo=%2Ftickets%3Fstatus%3DNEW%23top');
    });

    it('a 401 after a failed refresh redirects to sign-in preserving the return URL', async () => {
      const { router } = renderApp('/tickets');
      await screen.findByRole('heading', { level: 1, name: 'Tickets' });

      // The session dies server-side: the API answers 401 and the refresh is refused.
      server.use(
        rest.get(api('/tickets'), () =>
          HttpResponse.json({ title: 'Unauthorized', status: 401 }, { status: 401 }),
        ),
        ...anonymousHandlers(),
      );
      await act(async () => {
        await expect(http('/tickets')).rejects.toMatchObject({ status: 401 });
      });

      expect(await screen.findByRole('heading', { level: 1, name: 'Sign in' })).toBeInTheDocument();
      expect(currentUrl(router)).toBe('/login?returnTo=%2Ftickets');
      expect(getAccessToken()).toBeNull();
    });
  });

  describe('sign-in', () => {
    it('signs in, goes back to the return URL and keeps the token in memory only', async () => {
      server.use(...anonymousHandlers());
      const user = userEvent.setup();
      const { router } = renderApp('/dashboard');
      await screen.findByRole('heading', { level: 1, name: 'Sign in' });

      let loginBody: unknown;
      server.use(
        rest.post(api('/auth/login'), async ({ request }) => {
          loginBody = await request.json();
          return HttpResponse.json(tokenResponse());
        }),
        rest.get(api('/auth/me'), ({ request }) =>
          request.headers.get('Authorization')?.startsWith('Bearer test-')
            ? HttpResponse.json(testUser)
            : HttpResponse.json({ status: 401 }, { status: 401 }),
        ),
      );
      await signInAs(user, 'correct horse battery');

      expect(
        await screen.findByRole('heading', { level: 1, name: 'Dashboard' }),
      ).toBeInTheDocument();
      expect(currentUrl(router)).toBe('/dashboard');
      expect(loginBody).toEqual({ username: 'owner', password: 'correct horse battery' });
      expect(getAccessToken()).toMatch(/^test-/);
      expectNoTokenInBrowserStorage();
    });

    it('shows one generic message for any credential failure and stays on sign-in', async () => {
      server.use(
        ...anonymousHandlers(),
        rest.post(api('/auth/login'), () =>
          HttpResponse.json(
            { title: 'Unauthorized', status: 401, detail: 'Invalid username or password.' },
            { status: 401 },
          ),
        ),
      );
      const user = userEvent.setup();
      const { router } = renderApp('/login');
      await signInAs(user);

      expect(await screen.findByRole('alert')).toHaveTextContent(/Sign-in failed/);
      expect(currentUrl(router)).toBe('/login');
      expect(getAccessToken()).toBeNull();
    });

    it('validates the form before calling the server', async () => {
      server.use(...anonymousHandlers()); // no /auth/login handler: a call would fail the test
      const user = userEvent.setup();
      renderApp('/login');
      await user.click(await screen.findByRole('button', { name: 'Sign in' }));

      expect(await screen.findByText('Enter your username.')).toBeInTheDocument();
      expect(screen.getByText('Enter your password.')).toBeInTheDocument();
      expect(screen.getByLabelText('Username')).toHaveAttribute('aria-invalid', 'true');
      expect(screen.getByLabelText('Username')).toHaveAccessibleDescription('Enter your username.');
    });

    it('ignores a returnTo that leaves the app (open redirect)', async () => {
      // In one server.use call the first matching handler wins: overrides go first.
      server.use(
        rest.post(api('/auth/login'), () => HttpResponse.json(tokenResponse())),
        rest.get(api('/auth/me'), () => HttpResponse.json(testUser)),
        ...anonymousHandlers(),
      );
      const user = userEvent.setup();
      const { router } = renderApp('/login?returnTo=%2F%2Fevil.example%2Fphish');
      await signInAs(user);

      await screen.findByRole('heading', { level: 1, name: 'Kanban' });
      expect(currentUrl(router)).toBe('/kanban');
    });

    it('uses the auth scene palette and has no axe violations', async () => {
      server.use(...anonymousHandlers());
      document.documentElement.dataset.theme = 'night';
      const { container } = renderApp('/login');
      const heading = await screen.findByRole('heading', { level: 1, name: 'Sign in' });
      expect(heading.closest('.auth-scene')).not.toBeNull();
      expect(await axeViolations(container)).toEqual([]);
      delete document.documentElement.dataset.theme;
    });
  });

  describe('forced password change', () => {
    it('routes a user with pwd_change_required to the change-password page', async () => {
      server.use(
        rest.post(api('/auth/login'), () => HttpResponse.json(tokenResponse(undefined, true))),
        rest.get(api('/auth/me'), () => HttpResponse.json(pendingUser)),
        ...anonymousHandlers(),
      );
      const user = userEvent.setup();
      const { router } = renderApp('/tickets');
      await screen.findByRole('heading', { level: 1, name: 'Sign in' });
      await signInAs(user);

      expect(
        await screen.findByRole('heading', { level: 1, name: 'Choose a new password' }),
      ).toBeInTheDocument();
      expect(currentUrl(router)).toBe('/change-password?returnTo=%2Ftickets');
    });

    it('keeps a pending user out of the app until the password is changed', async () => {
      server.use(...signedInHandlers(pendingUser));
      const { router } = renderApp('/kanban');
      await screen.findByRole('heading', { level: 1, name: 'Choose a new password' });
      expect(currentUrl(router)).toBe('/change-password?returnTo=%2Fkanban');
    });

    it('changes the password, takes the new token and continues to the return URL', async () => {
      let changed = false;
      let passwordBody: unknown;
      server.use(
        rest.post(api('/auth/password'), async ({ request }) => {
          passwordBody = await request.json();
          changed = true;
          return HttpResponse.json(tokenResponse('test-after-change'));
        }),
        rest.get(api('/auth/me'), () => HttpResponse.json(changed ? testUser : pendingUser)),
        ...signedInHandlers(pendingUser),
      );
      const user = userEvent.setup();
      const { router } = renderApp('/kanban');
      await screen.findByRole('heading', { level: 1, name: 'Choose a new password' });

      await user.type(screen.getByLabelText('Current password'), 'initial-secret');
      await user.type(screen.getByLabelText('New password'), 'a much longer passphrase');
      await user.type(screen.getByLabelText('Confirm new password'), 'a much longer passphrase');
      await user.click(screen.getByRole('button', { name: 'Save new password' }));

      expect(await screen.findByRole('heading', { level: 1, name: 'Kanban' })).toBeInTheDocument();
      expect(currentUrl(router)).toBe('/kanban');
      expect(passwordBody).toEqual({
        currentPassword: 'initial-secret',
        newPassword: 'a much longer passphrase',
      });
      expect(getAccessToken()).toBe('test-after-change');
      expectNoTokenInBrowserStorage();
    });

    it('checks the policy client-side before calling the server', async () => {
      server.use(...signedInHandlers(pendingUser)); // no /auth/password handler
      const user = userEvent.setup();
      renderApp('/change-password');
      await screen.findByRole('heading', { level: 1, name: 'Choose a new password' });

      await user.type(screen.getByLabelText('Current password'), 'x');
      await user.type(screen.getByLabelText('New password'), 'short');
      await user.type(screen.getByLabelText('Confirm new password'), 'other');
      await user.click(screen.getByRole('button', { name: 'Save new password' }));
      expect(await screen.findByText('Use at least 12 characters.')).toBeInTheDocument();
      expect(screen.getByText('The passwords do not match.')).toBeInTheDocument();

      await user.clear(screen.getByLabelText('New password'));
      await user.type(screen.getByLabelText('New password'), 'my-owner-password');
      await user.click(screen.getByRole('button', { name: 'Save new password' }));
      expect(
        await screen.findByText('The password must not contain your username.'),
      ).toBeInTheDocument();
    });

    it('shows the server rule violation (422) and stays on the page', async () => {
      server.use(
        ...signedInHandlers(pendingUser),
        rest.post(api('/auth/password'), () =>
          HttpResponse.json(
            {
              title: 'Unprocessable Entity',
              status: 422,
              detail: 'Current password is incorrect.',
            },
            { status: 422 },
          ),
        ),
      );
      const user = userEvent.setup();
      const { router } = renderApp('/change-password');
      await screen.findByRole('heading', { level: 1, name: 'Choose a new password' });
      await user.type(screen.getByLabelText('Current password'), 'wrong-current');
      await user.type(screen.getByLabelText('New password'), 'a much longer passphrase');
      await user.type(screen.getByLabelText('Confirm new password'), 'a much longer passphrase');
      await user.click(screen.getByRole('button', { name: 'Save new password' }));

      expect(await screen.findByRole('alert')).toHaveTextContent('Current password is incorrect.');
      expect(router.state.location.pathname).toBe('/change-password');
    });

    it('has no axe violations', async () => {
      server.use(...signedInHandlers(pendingUser));
      const { container } = renderApp('/change-password');
      await screen.findByRole('heading', { level: 1, name: 'Choose a new password' });
      expect(await axeViolations(container)).toEqual([]);
    });
  });

  describe('sign-out', () => {
    it('calls /auth/logout and clears the in-memory token', async () => {
      const logoutRequests: Request[] = [];
      server.use(
        rest.post(api('/auth/logout'), ({ request }) => {
          logoutRequests.push(request.clone());
          return new HttpResponse(null, { status: 204 });
        }),
      );
      const user = userEvent.setup();
      const { router } = renderApp('/kanban');
      await screen.findByRole('heading', { level: 1, name: 'Kanban' });
      const token = getAccessToken();
      expect(token).not.toBeNull();

      await user.click(screen.getByRole('button', { name: 'Sign out' }));

      expect(await screen.findByRole('heading', { level: 1, name: 'Sign in' })).toBeInTheDocument();
      await waitFor(() => expect(currentUrl(router)).toBe('/login'));
      expect(logoutRequests).toHaveLength(1);
      expect(logoutRequests[0]?.headers.get('X-Requested-With')).toBe('pitscc');
      expect(logoutRequests[0]?.headers.get('Authorization')).toBe(`Bearer ${token}`);
      expect(getAccessToken()).toBeNull();
    });

    it('still signs out locally when the logout call fails', async () => {
      server.use(rest.post(api('/auth/logout'), () => HttpResponse.error()));
      const user = userEvent.setup();
      renderApp('/kanban');
      await screen.findByRole('heading', { level: 1, name: 'Kanban' });
      await user.click(screen.getByRole('button', { name: 'Sign out' }));

      expect(await screen.findByRole('heading', { level: 1, name: 'Sign in' })).toBeInTheDocument();
      expect(getAccessToken()).toBeNull();
    });
  });
});
