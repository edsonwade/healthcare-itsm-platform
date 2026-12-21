import { http as rest, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { createSseParser, openEventStream, type ServerEvent } from '@/lib/api/sse';
import { clearAccessToken, getAccessToken, setAccessToken } from '@/lib/auth/tokenStore';
import { api, server } from '@/test/msw/server';

function parseAll(chunks: string[]) {
  const events: ServerEvent[] = [];
  const parser = createSseParser((e) => events.push(e));
  chunks.forEach((chunk) => parser.push(chunk));
  return { events, parser };
}

/** text/event-stream response whose body is written in the given chunks. */
function streamResponse(chunks: string[]) {
  const encoder = new TextEncoder();
  const body = new ReadableStream<Uint8Array>({
    start(controller) {
      chunks.forEach((chunk) => controller.enqueue(encoder.encode(chunk)));
      controller.close();
    },
  });
  return new HttpResponse(body, { headers: { 'Content-Type': 'text/event-stream' } });
}

describe('SSE parser', () => {
  it('parses typed events, ids and multi-line data', () => {
    const { events } = parseAll([
      'event: ticket.updated\nid: 7\ndata: {"id":1}\n\n',
      'data: line one\ndata: line two\n\n',
    ]);
    expect(events).toEqual([
      { type: 'ticket.updated', data: '{"id":1}', id: '7' },
      { type: 'message', data: 'line one\nline two', id: '7' },
    ]);
  });

  it('handles chunks split anywhere, including inside CRLF', () => {
    const { events } = parseAll(['ev', 'ent: a\r', '\ndata: x', '\r', '\n\r', '\n']);
    expect(events).toEqual([{ type: 'a', data: 'x', id: undefined }]);
  });

  it('accepts CR-only line endings', () => {
    const { events } = parseAll(['data: x\r\rdata: y\r\r', ' ']);
    expect(events.map((e) => e.data)).toEqual(['x', 'y']);
  });

  it('ignores comments, unknown fields and events without data', () => {
    const { events } = parseAll([': keep-alive\n\nfoo: bar\nevent: empty\n\ndata\n\n']);
    expect(events).toEqual([{ type: 'message', data: '', id: undefined }]);
  });

  it('records the retry field and ignores invalid values', () => {
    const { parser } = parseAll(['retry: 2500\n\nretry: soon\n\n']);
    expect(parser.retryMs).toBe(2500);
  });

  it('does not dispatch an event until its blank line arrives', () => {
    const { events } = parseAll(['data: pending\n']);
    expect(events).toEqual([]);
  });
});

describe('openEventStream', () => {
  afterEach(() => {
    clearAccessToken();
  });

  it('opens the stream with fetch + Bearer, no token in the URL, and Last-Event-ID', async () => {
    let request: Request | undefined;
    server.use(
      rest.get(api('/stream'), ({ request: r }) => {
        request = r;
        return streamResponse(['id: 41\nevent: ping\ndata: 1\n\n', 'id: 42\ndata: 2\n\n']);
      }),
    );
    setAccessToken('secret-token');
    const events: ServerEvent[] = [];

    const end = await openEventStream({
      path: '/stream',
      signal: new AbortController().signal,
      lastEventId: '40',
      onEvent: (e) => events.push(e),
    });

    expect(request?.headers.get('Authorization')).toBe('Bearer secret-token');
    expect(request?.headers.get('Accept')).toBe('text/event-stream');
    expect(request?.headers.get('Last-Event-ID')).toBe('40');
    expect(request?.url).toBe(api('/stream'));
    expect(request?.url).not.toContain('secret-token');
    expect(events.map((e) => e.data)).toEqual(['1', '2']);
    expect(end.lastEventId).toBe('42');
  });

  it('keeps the stream out of the HTTP cache, so a second tab is not held back', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch');
    server.use(rest.get(api('/stream'), () => streamResponse(['data: ok\n\n'])));
    setAccessToken('secret-token');
    try {
      await openEventStream({
        path: '/stream',
        signal: new AbortController().signal,
        onEvent: () => undefined,
      });
      expect(fetchSpy.mock.calls[0]?.[1]).toMatchObject({ cache: 'no-store' });
    } finally {
      fetchSpy.mockRestore();
    }
  });

  it('refreshes once and reopens with the new token on 401', async () => {
    const seen: (string | null)[] = [];
    server.use(
      rest.get(api('/stream'), ({ request }) => {
        const auth = request.headers.get('Authorization');
        seen.push(auth);
        return auth === 'Bearer fresh'
          ? streamResponse(['data: ok\n\n'])
          : HttpResponse.json({ title: 'Unauthorized', status: 401 }, { status: 401 });
      }),
      rest.post(api('/auth/refresh'), () =>
        HttpResponse.json({
          accessToken: 'fresh',
          tokenType: 'Bearer',
          expiresIn: 600,
          passwordChangeRequired: false,
        }),
      ),
    );
    setAccessToken('expired');

    const events: ServerEvent[] = [];
    await openEventStream({
      path: '/stream',
      signal: new AbortController().signal,
      onEvent: (e) => events.push(e),
    });
    expect(seen).toEqual(['Bearer expired', 'Bearer fresh']);
    expect(getAccessToken()).toBe('fresh');
    expect(events.map((e) => e.data)).toEqual(['ok']);
  });

  it('rejects with ApiError when the stream cannot be opened', async () => {
    server.use(
      rest.get(api('/stream'), () =>
        HttpResponse.json({ title: 'Forbidden', status: 403 }, { status: 403 }),
      ),
    );
    setAccessToken('t');
    await expect(
      openEventStream({ path: '/stream', signal: new AbortController().signal, onEvent: () => {} }),
    ).rejects.toMatchObject({ status: 403 });
  });
});
