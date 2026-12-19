import { useEffect, useRef, useState } from 'react';
import { openEventStream, type ServerEvent } from '@/lib/api/sse';
import { isApiError } from '@/lib/api/apiError';

export type ServerEventsStatus = 'idle' | 'connecting' | 'open' | 'reconnecting' | 'stopped';

export type UseServerEventsOptions = {
  /** Called for every event; features map events to setQueryData / invalidateQueries. */
  onEvent: (event: ServerEvent) => void;
  /** Connect only while true (e.g. once signed in). */
  enabled?: boolean;
  /** API path of the stream (default "/stream"). */
  path?: string;
  /** First reconnect delay; doubles per failed attempt up to `maxBackoffMs`. */
  initialBackoffMs?: number;
  maxBackoffMs?: number;
};

/**
 * Keeps one authenticated SSE stream open (ADR-006/019): fetch streaming with the Bearer header,
 * automatic reconnect with exponential backoff, a fresh access token per connection and
 * `Last-Event-ID` resume. The stream is closed when the component unmounts or `enabled` turns
 * false. A 401/403 that a refresh could not fix stops reconnecting (status "stopped").
 */
export function useServerEvents({
  onEvent,
  enabled = true,
  path = '/stream',
  initialBackoffMs = 1_000,
  maxBackoffMs = 30_000,
}: UseServerEventsOptions): ServerEventsStatus {
  const [status, setStatus] = useState<ServerEventsStatus>('idle');
  const onEventRef = useRef(onEvent);

  useEffect(() => {
    onEventRef.current = onEvent;
  }, [onEvent]);

  useEffect(() => {
    if (!enabled) return undefined;
    const controller = new AbortController();
    let timer: ReturnType<typeof setTimeout> | undefined;
    let lastEventId: string | undefined;
    let attempt = 0;

    const wait = (ms: number) =>
      new Promise<void>((resolve) => {
        timer = setTimeout(resolve, ms);
      });

    const run = async () => {
      while (!controller.signal.aborted) {
        setStatus(attempt === 0 ? 'connecting' : 'reconnecting');
        let delay = Math.min(initialBackoffMs * 2 ** attempt, maxBackoffMs);
        try {
          const end = await openEventStream({
            path,
            signal: controller.signal,
            lastEventId,
            onOpen: () => {
              attempt = 0;
              setStatus('open');
            },
            onEvent: (event) => {
              if (event.id !== undefined) lastEventId = event.id;
              onEventRef.current(event);
            },
          });
          // Normal end (e.g. token expiry closes the emitter): reconnect soon with a fresh token.
          lastEventId = end.lastEventId ?? lastEventId;
          delay = end.retryMs ?? initialBackoffMs;
        } catch (error) {
          if (controller.signal.aborted) return;
          if (isApiError(error) && (error.status === 401 || error.status === 403)) {
            setStatus('stopped');
            return;
          }
          attempt += 1;
        }
        if (controller.signal.aborted) return;
        setStatus('reconnecting');
        await wait(delay);
      }
    };

    void run();
    return () => {
      controller.abort();
      if (timer !== undefined) clearTimeout(timer);
    };
  }, [enabled, path, initialBackoffMs, maxBackoffMs]);

  // Derived rather than set in the effect: a disabled stream is always idle.
  return enabled ? status : 'idle';
}
