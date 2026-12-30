import { Bell } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { useUnreadCount } from '../api';

type NotificationBellProps = {
  onClick: () => void;
  open: boolean;
};

export function NotificationBell({ onClick, open }: NotificationBellProps) {
  const t = useT();
  const { data } = useUnreadCount();
  const count = data?.unreadCount ?? 0;

  return (
    <Button
      variant="ghost"
      aria-label={count > 0 ? `${String(count)} ${t('unread notifications')}` : t('Notifications')}
      aria-expanded={open}
      aria-haspopup="dialog"
      onClick={onClick}
      className={cn('relative px-2', open && 'bg-accent')}
    >
      <Bell aria-hidden="true" className="size-5" />
      {count > 0 ? (
        <span
          aria-hidden="true"
          className="absolute -right-0.5 -top-0.5 flex size-5 items-center justify-center rounded-full bg-destructive text-[11px] font-bold leading-none text-destructive-foreground"
        >
          {count > 99 ? '99+' : count}
        </span>
      ) : null}
    </Button>
  );
}
