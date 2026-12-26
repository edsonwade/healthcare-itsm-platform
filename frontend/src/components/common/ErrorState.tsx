import { RefreshCw, TriangleAlert } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';

export type ErrorStateProps = {
  title?: string;
  /** Human-readable cause, e.g. ProblemDetail.detail. Never hide errors silently. */
  description?: string;
  onRetry?: () => void;
  retryLabel?: string;
  className?: string | undefined;
};

/** Error data view with a retry action; announced to assistive technology (role="alert"). */
export function ErrorState({
  title = 'Something went wrong',
  description,
  onRetry,
  retryLabel = 'Try again',
  className,
}: ErrorStateProps) {
  const t = useT();
  return (
    <div
      role="alert"
      className={cn(
        'flex flex-col items-center justify-center gap-3 rounded-xl border border-destructive/40 px-6 py-10 text-center',
        className,
      )}
    >
      <TriangleAlert aria-hidden="true" className="size-8 text-destructive" />
      <p className="font-display text-lg font-light text-foreground">{t(title)}</p>
      {description !== undefined ? (
        <p className="max-w-md text-sm text-muted-foreground">{t(description)}</p>
      ) : null}
      {onRetry !== undefined ? (
        <Button variant="secondary" size="sm" onClick={onRetry} className="mt-1">
          <RefreshCw aria-hidden="true" className="size-4" />
          {t(retryLabel)}
        </Button>
      ) : null}
    </div>
  );
}
