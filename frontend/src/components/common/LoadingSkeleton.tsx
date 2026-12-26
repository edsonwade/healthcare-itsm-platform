import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';

export type LoadingSkeletonProps = {
  /** Number of placeholder lines. */
  rows?: number;
  /** Screen-reader text describing what is loading. */
  label?: string;
  className?: string | undefined;
};

/** Skeleton placeholder for a loading data view; pulse disabled under prefers-reduced-motion. */
export function LoadingSkeleton({ rows = 3, label = 'Loading…', className }: LoadingSkeletonProps) {
  const t = useT();
  return (
    <div role="status" aria-busy="true" className={cn('flex flex-col gap-3', className)}>
      <span className="sr-only">{t(label)}</span>
      {Array.from({ length: rows }, (_, index) => (
        <div
          key={index}
          aria-hidden="true"
          data-testid="skeleton-row"
          className={cn(
            'h-4 rounded-md bg-muted motion-safe:animate-pulse',
            index === rows - 1 && rows > 1 ? 'w-2/3' : 'w-full',
          )}
        />
      ))}
    </div>
  );
}
