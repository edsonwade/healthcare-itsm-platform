import { useQueryClient } from '@tanstack/react-query';
import { useCallback, useRef, useState } from 'react';
import { useAuth } from '@/features/auth/authContext';
import { useServerEvents } from '@/hooks/useServerEvents';
import { queryKeys } from '@/lib/api/queryKeys';
import type { ServerEvent } from '@/lib/api/sse';
import { NotificationBell } from './NotificationBell';
import { NotificationList } from './NotificationList';

export function NotificationCenter() {
  const [open, setOpen] = useState(false);
  const { state } = useAuth();
  const authenticated = state.status === 'authenticated';
  const qc = useQueryClient();
  const liveRef = useRef<HTMLDivElement>(null);

  const onEvent = useCallback(
    (event: ServerEvent) => {
      if (event.type !== 'notification') return;
      void qc.invalidateQueries({ queryKey: queryKeys.notifications.all });
      void qc.invalidateQueries({ queryKey: queryKeys.notifications.unreadCount() });
      try {
        const payload = JSON.parse(event.data) as { title?: string };
        if (liveRef.current !== null && payload.title !== undefined) {
          liveRef.current.textContent = payload.title;
        }
      } catch {
        // SSE data may not be JSON — ignore
      }
    },
    [qc],
  );

  useServerEvents({ onEvent, enabled: authenticated });

  return (
    <div className="relative">
      <NotificationBell onClick={() => setOpen((o) => !o)} open={open} />
      {open ? <NotificationList onClose={() => setOpen(false)} /> : null}
      <div ref={liveRef} aria-live="polite" aria-atomic="true" className="sr-only" />
    </div>
  );
}
