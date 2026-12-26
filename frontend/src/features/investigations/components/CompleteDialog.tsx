import { useId, useLayoutEffect, useRef } from 'react';
import { Button } from '@/components/ui/button';
import { FormAlert } from '@/features/tickets/components/fields';
import { tr } from '@/lib/i18n';

export type CompleteDialogProps = {
  title: string;
  running: boolean;
  pending: boolean;
  error: string | null;
  onConfirm: () => void;
  onCancel: () => void;
};

/**
 * Confirms completing an investigation: it cannot be edited or worked on afterwards, and running
 * sessions stop. A native modal dialog keeps focus inside, closes on Escape and gives focus back.
 */
export function CompleteDialog({
  title,
  running,
  pending,
  error,
  onConfirm,
  onCancel,
}: CompleteDialogProps) {
  const id = useId();
  const dialogRef = useRef<HTMLDialogElement>(null);

  useLayoutEffect(() => {
    const dialog = dialogRef.current;
    dialog?.showModal();
    return () => dialog?.close();
  }, []);

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={`${id}-title`}
      aria-describedby={`${id}-description`}
      onCancel={(event) => {
        event.preventDefault();
        onCancel();
      }}
      className="w-full max-w-lg rounded-xl border border-border bg-background p-6 text-foreground backdrop:bg-black/50"
    >
      <div className="flex flex-col gap-4">
        <div>
          <h2 id={`${id}-title`} className="font-display text-2xl font-light">
            {tr('Complete investigation')}
          </h2>
          <p className="mt-1 break-words text-sm">{title}</p>
          <p id={`${id}-description`} className="mt-1 text-sm text-muted-foreground">
            {tr('It can no longer be edited or worked on.')}
            {running ? ` ${tr('Sessions still running on it stop now.')}` : ''}
          </p>
        </div>
        {error !== null ? <FormAlert>{error}</FormAlert> : null}
        <div className="flex justify-end gap-2">
          <Button variant="ghost" onClick={onCancel}>
            Cancel
          </Button>
          <Button variant="primary" disabled={pending} onClick={onConfirm}>
            {pending ? 'Completing…' : 'Complete investigation'}
          </Button>
        </div>
      </div>
    </dialog>
  );
}
