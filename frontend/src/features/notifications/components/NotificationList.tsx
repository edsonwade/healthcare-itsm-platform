import {
  AlertTriangle,
  Bell,
  CheckCheck,
  FileUp,
  Loader2,
  type LucideIcon,
  RefreshCcw,
  Ticket,
  TriangleAlert,
  X,
} from 'lucide-react';
import { useEffect, useRef } from 'react';
import { Link } from 'react-router';
import { Button } from '@/components/ui/button';
import { useT } from '@/lib/i18n';
import { formatDateTime } from '@/lib/time';
import { cn } from '@/lib/utils';
import { useMarkAllRead, useMarkRead, useNotifications } from '../api';
import type { Notification, NotificationType } from '../types';

const ICON_MAP: Record<NotificationType, LucideIcon> = {
  TICKET_CREATED: Ticket,
  TICKET_REOPENED: RefreshCcw,
  SLA_AT_RISK: AlertTriangle,
  SLA_BREACHED: TriangleAlert,
  IMPORT_COMPLETED: FileUp,
};

const COLOR_MAP: Record<NotificationType, string> = {
  TICKET_CREATED: 'text-primary',
  TICKET_REOPENED: 'text-amber-500',
  SLA_AT_RISK: 'text-orange-500',
  SLA_BREACHED: 'text-destructive',
  IMPORT_COMPLETED: 'text-emerald-500',
};

type NotificationListProps = {
  onClose: () => void;
};

export function NotificationList({ onClose }: NotificationListProps) {
  const t = useT();
  const panelRef = useRef<HTMLDivElement>(null);
  const { data, isLoading, isError, fetchNextPage, hasNextPage, isFetchingNextPage } =
    useNotifications();
  const markRead = useMarkRead();
  const markAllRead = useMarkAllRead();

  const notifications = data?.pages.flatMap((page) => page.content) ?? [];
  const hasUnread = notifications.some((n) => !n.read);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, [onClose]);

  useEffect(() => {
    const onClick = (e: MouseEvent) => {
      if (panelRef.current !== null && !panelRef.current.contains(e.target as Node)) {
        onClose();
      }
    };
    document.addEventListener('mousedown', onClick);
    return () => document.removeEventListener('mousedown', onClick);
  }, [onClose]);

  const sentinelRef = useRef<HTMLLIElement>(null);

  useEffect(() => {
    const node = sentinelRef.current;
    if (node === null || !hasNextPage || isFetchingNextPage) return undefined;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries[0]?.isIntersecting === true) void fetchNextPage();
      },
      { threshold: 0.1 },
    );
    observer.observe(node);
    return () => observer.disconnect();
  }, [hasNextPage, isFetchingNextPage, fetchNextPage]);

  return (
    <div
      ref={panelRef}
      role="dialog"
      aria-label={t('Notifications')}
      className="absolute right-0 top-full z-50 mt-2 w-96 max-w-[calc(100vw-2rem)] overflow-hidden rounded-xl border border-foreground/8 bg-card shadow-xl"
    >
      <div className="flex items-center justify-between border-b border-foreground/8 px-4 py-3">
        <h2 className="text-sm font-semibold">{t('Notifications')}</h2>
        <div className="flex items-center gap-1">
          {hasUnread ? (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => markAllRead.mutate()}
              disabled={markAllRead.isPending}
              className="text-xs"
            >
              <CheckCheck aria-hidden="true" className="mr-1 size-3.5" />
              Mark all as read
            </Button>
          ) : null}
          <Button variant="ghost" size="sm" aria-label={t('Close')} onClick={onClose}>
            <X aria-hidden="true" className="size-4" />
          </Button>
        </div>
      </div>

      <div className="max-h-[28rem] overflow-y-auto">
        {isLoading ? (
          <div className="flex items-center justify-center py-12">
            <Loader2 aria-hidden="true" className="size-5 animate-spin text-muted-foreground" />
            <span className="sr-only">{t('Loading')}</span>
          </div>
        ) : isError ? (
          <p className="px-4 py-8 text-center text-sm text-muted-foreground">
            {t('Notifications could not be loaded.')}
          </p>
        ) : notifications.length === 0 ? (
          <div className="flex flex-col items-center gap-2 px-4 py-10 text-center">
            <Bell aria-hidden="true" className="size-8 text-muted-foreground/40" />
            <p className="text-sm font-medium text-muted-foreground">{t('No notifications yet')}</p>
            <p className="text-xs text-muted-foreground/70">
              {t('You will see alerts here when tickets arrive or SLA deadlines approach.')}
            </p>
          </div>
        ) : (
          <ul aria-label={t('Notifications')}>
            {notifications.map((n) => (
              <NotificationItem
                key={n.id}
                notification={n}
                onMarkRead={() => markRead.mutate(n.id)}
              />
            ))}
            {hasNextPage ? (
              <li ref={sentinelRef} className="flex justify-center py-3">
                {isFetchingNextPage ? (
                  <Loader2
                    aria-hidden="true"
                    className="size-4 animate-spin text-muted-foreground"
                  />
                ) : null}
              </li>
            ) : null}
          </ul>
        )}
      </div>
    </div>
  );
}

function NotificationItem({
  notification: n,
  onMarkRead,
}: {
  notification: Notification;
  onMarkRead: () => void;
}) {
  const Icon = ICON_MAP[n.type];
  const color = COLOR_MAP[n.type];
  const content = (
    <div
      className={cn(
        'flex gap-3 px-4 py-3 text-left transition-colors hover:bg-accent/50',
        !n.read && 'bg-primary/5',
      )}
    >
      <span className={cn('mt-0.5 shrink-0', color)} aria-hidden="true">
        <Icon className="size-4" />
      </span>
      <div className="min-w-0 flex-1">
        <p className={cn('text-sm leading-snug', !n.read && 'font-semibold')}>{n.title}</p>
        {n.body !== null ? (
          <p className="mt-0.5 line-clamp-2 text-xs text-muted-foreground">{n.body}</p>
        ) : null}
        <p className="mt-1 text-[11px] text-muted-foreground/70">{formatDateTime(n.createdAt)}</p>
      </div>
      {!n.read ? (
        <span className="mt-2 size-2 shrink-0 rounded-full bg-primary" aria-label="Unread" />
      ) : null}
    </div>
  );

  const handleClick = () => {
    if (!n.read) onMarkRead();
  };

  if (n.ticketId !== null) {
    return (
      <li>
        <Link to={`/tickets/${n.ticketId}`} onClick={handleClick} className="block">
          {content}
        </Link>
      </li>
    );
  }

  return (
    <li>
      <button type="button" onClick={handleClick} className="block w-full">
        {content}
      </button>
    </li>
  );
}
