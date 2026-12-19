import { QueryClient } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '@/app/AppProviders';
import { http } from '@/lib/api/http';
import { clearAccessToken, setAccessToken } from '@/lib/auth/tokenStore';
import { api, server } from '@/test/msw/server';

describe('AppProviders', () => {
  afterEach(() => {
    clearAccessToken();
  });

  it('on a failed refresh calls the app handler and clears cached server data', async () => {
    server.use(
      rest.get(api('/tickets'), () =>
        HttpResponse.json({ title: 'Unauthorized', status: 401 }, { status: 401 }),
      ),
      rest.post(api('/auth/refresh'), () =>
        HttpResponse.json({ title: 'Unauthorized', status: 401 }, { status: 401 }),
      ),
    );
    const queryClient = new QueryClient();
    queryClient.setQueryData(['tickets'], ['cached']);
    const onUnauthorized = vi.fn();
    setAccessToken('expired');

    const { unmount } = render(
      <AppProviders queryClient={queryClient} onUnauthorized={onUnauthorized}>
        <p>child</p>
      </AppProviders>,
    );

    await expect(http('/tickets')).rejects.toMatchObject({ status: 401 });
    expect(onUnauthorized).toHaveBeenCalledOnce();
    expect(queryClient.getQueryData(['tickets'])).toBeUndefined();
    unmount();
  });
});
