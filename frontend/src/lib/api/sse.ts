import { getAccessToken } from '@/lib/auth/tokenStore';
import { parseApiError } from './apiError';
import { apiUrl, refreshAccessToken } from './http';

/*
 * Server-Sent Events over `fetch` streaming (ADR-006, ADR-019). EventSource cannot send the
 * Authorization header, and the token must never go in the URL, so the stream is opened with
 * fetch + Bearer and the text/event-stream wire format is parsed here.
 */

export type ServerEvent = {
  /** `event:` field; "message" when absent (SSE default). */
  type: string;
  data: string;
  /** Last `id:` seen on the stream (carried over per the SSE spec), if any. */
  id: string | undefined;
};

export type SseParser = {
  push(chunk: string): void;
  /** Reconnection delay requested by the server with `retry:`, if any. */
  readonly retryMs: number | undefined;
};

/** Incremental text/event-stream parser (WHATWG HTML "Server-sent events" interpretation). */
export function createSseParser(onEvent: (event: ServerEvent) => void): SseParser {
  let buffer = '';
  let data: string[] = [];
  let type = '';
  let lastId: string | undefined;
  let retryMs: number | undefined;

  function dispatch() {
    if (data.length > 0) {
      onEvent({ type: type === '' ? 'message' : type, data: data.join('\n'), id: lastId });
    }
    data = [];
    type = '';
  }

  function processLine(line: string) {
    if (line === '') {
      dispatch();
      return;
    }
    if (line.startsWith(':')) return; // comment / keep-alive
    const colon = line.indexOf(':');
    const field = colon === -1 ? line : line.slice(0, colon);
    let value = colon === -1 ? '' : line.slice(colon + 1);
    if (value.startsWith(' ')) value = value.slice(1);

    switch (field) {
      case 'data':
        data.push(value);
        break;
      case 'event':
        type = value;
        break;
      case 'id':
        if (!value.includes('\0')) lastId = value;
        break;
      case 'retry':
        if (/^\d+$/.test(value)) retryMs = Number(value);
        break;
      default:
        break; // unknown fields are ignored
    }
  }

  return {
    push(chunk: string) {
      buffer += chunk;
      // Lines end with CRLF, LF or CR. A trailing CR may be the first half of a CRLF split
      // across chunks, so it is kept in the buffer until the next chunk arrives.
      const pattern = /\r\n|\n|\r(?!$)/g;
      let start = 0;
      for (let match = pattern.exec(buffer); match !== null; match = pattern.exec(buffer)) {
        processLine(buffer.slice(start, match.index));
        start = match.index + match[0].length;
      }
      buffer = buffer.slice(start);
    },
    get retryMs() {
      return retryMs;
    },
  };
}

export type OpenStreamOptions = {
  /** API path, e.g. "/stream". */
  path: string;
  onEvent: (event: ServerEvent) => void;
  /** Called once the server accepted the stream (HTTP 2xx). */
  onOpen?: () => void;
  signal: AbortSignal;
  /** Sent as `Last-Event-ID` so the server can replay missed events. */
  lastEventId?: string | undefined;
};

export type StreamEnd = {
  /** Last event id received, to resume from on reconnect. */
  lastEventId: string | undefined;
  /** Server-requested reconnection delay (`retry:`), if any. */
  retryMs: number | undefined;
};

/**
 * Opens one authenticated event stream and reads it until the server closes it (e.g. when the
 * access token expires) or `signal` aborts. A 401 at open triggers one refresh and one retry.
 * Rejects with ApiError when the stream cannot be opened.
 */
export async function openEventStream(options: OpenStreamOptions): Promise<StreamEnd> {
  const url = apiUrl(options.path);
  let lastEventId = options.lastEventId;

  const connect = (token: string | null) => {
    const headers: Record<string, string> = {
      Accept: 'text/event-stream',
      'Cache-Control': 'no-cache',
    };
    if (token !== null) headers.Authorization = `Bearer ${token}`;
    if (lastEventId !== undefined) headers['Last-Event-ID'] = lastEventId;
    // no-store: Firefox holds a second GET of a cacheable URL until the first one ends, and a
    // stream never ends, so a second tab would wait forever (found by the TASK-030 E2E test).
    return fetch(url, {
      headers,
      credentials: 'same-origin',
      cache: 'no-store',
      signal: options.signal,
    });
  };

  let response = await connect(getAccessToken());
  if (response.status === 401) {
    const token = await refreshAccessToken();
    if (token !== null) response = await connect(token);
  }
  if (!response.ok || response.body === null) throw await parseApiError(response);
  options.onOpen?.();

  const parser = createSseParser((event) => {
    lastEventId = event.id;
    options.onEvent(event);
  });
  const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
  try {
    for (;;) {
      const { done, value } = await reader.read();
      if (done) break;
      parser.push(value);
    }
  } finally {
    reader.releaseLock();
  }
  return { lastEventId, retryMs: parser.retryMs };
}
