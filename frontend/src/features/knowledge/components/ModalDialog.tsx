import { useId, useLayoutEffect, useRef, type ReactNode } from 'react';
import { tr } from '@/lib/i18n';

export type ModalDialogProps = {
  title: string;
  description: string;
  /** While true, Escape does not close it. */
  pending: boolean;
  onCancel: () => void;
  children: ReactNode;
};

/** Native modal dialog, open while mounted: the browser keeps focus inside and gives it back. */
export function ModalDialog({ title, description, pending, onCancel, children }: ModalDialogProps) {
  const id = useId();
  const dialogRef = useRef<HTMLDialogElement>(null);

  // Layout effect: it must close before the element leaves the page for focus to be given back.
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
        if (!pending) onCancel();
      }}
      className="w-full max-w-xl rounded-xl border border-border bg-background p-6 text-foreground backdrop:bg-black/50"
    >
      <div className="flex flex-col gap-4">
        <div>
          <h2 id={`${id}-title`} className="font-display text-2xl font-light">
            {tr(title)}
          </h2>
          <p id={`${id}-description`} className="mt-1 text-sm text-muted-foreground">
            {tr(description)}
          </p>
        </div>
        {children}
      </div>
    </dialog>
  );
}
