import { renderHook, waitFor } from '@testing-library/react';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useServerEvents } from '@/hooks/useServerEvents';
import { clearAccessToken, setAccessToken } from '@/lib/auth/tokenStore';
import { api, server } from '@/test/msw/server';

function streamResponse(text: string) {
  const body = new ReadableStream<Uint8Array>({
    start(controller) {
      controller.enqueue(new TextEncoder().encode(text));
      controller.close();
    },
  });
  return new HttpResponse(body, { headers: { 'Content-Type': 'text/event-stream' } });
}

/** A stream that stays open until the request is aborted. */
function openStream(text: string, signal: AbortSignal) {
  const body = new ReadableStream<Uint8Array>({
    start(controller) {
      controller.enqueue(new TextEncoder().encode(text));
      signal.addEventListener('abort', () => controller.error(new DOMException('', 'AbortError')));
    },
  });
  return new HttpResponse(body, { headers: { 'Content-Type': 'text/event-stream' } });
}

describe('useServerEvents', () => {
  afterEach(() => {
    clearAccessToken();
  });

  it('reconnects after the server closes the stream, with a fresh token and Last-Event-ID', async () => {
    const requests: { auth: string | null; lastEventId: string | null }[] = [];
    server.use(
      rest.get(api('/stream'), ({ request }) => {
        requests.push({
          auth: request.headers.get('Authorization'),
          lastEventId: request.headers.get('Last-Event-ID'),
        });
        if (requests.length === 1) {
          // Server ends the first stream (as when the access token expires).
          setAccessToken('second-token');
          return streamResponse('id: 5\nevent: ticket.updated\ndata: {"id":1}\n\n');
        }
        return openStream('id: 6\ndata: next\n\n', request.signal);
      }),
    );
    setAccessToken('first-token');
    const onEvent = vi.fn();

    const { result, unmount } = renderHook(() =>
      useServerEvents({ onEvent, initialBackoffMs: 5, maxBackoffMs: 20 }),
    );

    await waitFor(() => expect(onEvent).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(result.current).toBe('open'));
    expect(onEvent.mock.calls.map(([e]) => (e as { data: string }).data)).toEqual([
      '{"id":1}',
      'next',
    ]);
    expect(requests).toEqual([
      { auth: 'Bearer first-token', lastEventId: null },
      { auth: 'Bearer second-token', lastEventId: '5' },
    ]);
    unmount();
  });

  it('retries with backoff after a network failure', async () => {
    let calls = 0;
    server.use(
      rest.get(api('/stream'), ({ request }) => {
        calls += 1;
        return calls === 1 ? HttpResponse.error() : openStream('data: up\n\n', request.signal);
      }),
    );
    setAccessToken('t');
    const onEvent = vi.fn();

    const { result, unmount } = renderHook(() =>
      useServerEvents({ onEvent, initialBackoffMs: 5, maxBackoffMs: 20 }),
    );
    await waitFor(() => expect(onEvent).toHaveBeenCalledOnce());
    expect(result.current).toBe('open');
    expect(calls).toBe(2);
    unmount();
  });

  it('stops reconnecting when the session cannot be refreshed (401)', async () => {
    let streamCalls = 0;
    server.use(
      rest.get(api('/stream'), () => {
        streamCalls += 1;
        return HttpResponse.json({ title: 'Unauthorized', status: 401 }, { status: 401 });
      }),
      rest.post(api('/auth/refresh'), () =>
        HttpResponse.json({ title: 'Unauthorized', status: 401 }, { status: 401 }),
      ),
    );
    setAccessToken('expired');

    const { result, unmount } = renderHook(() =>
      useServerEvents({ onEvent: vi.fn(), initialBackoffMs: 5 }),
    );
    await waitFor(() => expect(result.current).toBe('stopped'));
    await new Promise((resolve) => setTimeout(resolve, 30));
    expect(streamCalls).toBe(1);
    unmount();
  });

  it('opens nothing while disabled', async () => {
    // Any request would fail the test (onUnhandledRequest: "error").
    const { result } = renderHook(() => useServerEvents({ onEvent: vi.fn(), enabled: false }));
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(result.current).toBe('idle');
  });
});
