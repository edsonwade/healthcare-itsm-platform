import { Star } from 'lucide-react';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { useCanWrite, useToggleFavorite } from '../api';

export type FavoriteButtonProps = {
  ticketId: string;
  reference: string;
  favorite: boolean;
  className?: string;
};

/** Star toggle; a pressed button (aria-pressed), named after the ticket reference. */
export function FavoriteButton({ ticketId, reference, favorite, className }: FavoriteButtonProps) {
  const canWrite = useCanWrite();
  const toggle = useToggleFavorite();
  const label = favorite ? `Remove ${reference} from favorites` : `Add ${reference} to favorites`;
  return (
    <span className="inline-flex items-center gap-1">
      <button
        type="button"
        aria-pressed={favorite}
        aria-label={label}
        title={label}
        disabled={!canWrite || toggle.isPending}
        onClick={() => toggle.mutate({ id: ticketId, favorite: !favorite })}
        className={cn(
          'inline-flex size-8 items-center justify-center rounded-full text-muted-foreground hover:bg-accent hover:text-foreground',
          'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring disabled:opacity-50',
          favorite && 'text-foreground',
          className,
        )}
      >
        <Star aria-hidden="true" className={cn('size-4', favorite && 'fill-current')} />
      </button>
      {toggle.isError ? (
        <span role="alert" className="text-xs text-destructive">
          {tr('Favorite not saved.')}
        </span>
      ) : null}
    </span>
  );
}
