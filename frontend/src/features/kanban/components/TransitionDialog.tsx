import { zodResolver } from '@hookform/resolvers/zod';
import { useEffect, useId, useLayoutEffect, useRef } from 'react';
import { useForm } from 'react-hook-form';
import { Button } from '@/components/ui/button';
import { TextAreaField } from '@/features/tickets/components/fields';
import type { TicketSummary } from '@/features/tickets/types';
import { transitionFormSchema, type TransitionFormValues } from '../schemas';

const COPY = {
  RESOLVED: {
    title: 'Resolve',
    description: 'Summarize how it was solved. The summary is kept in the status history.',
    field: 'Resolution summary',
    submit: 'Resolve ticket',
  },
  REOPENED: {
    title: 'Reopen',
    description: 'Say why it is open again. Reopening starts a new resolution cycle.',
    field: 'Reason for reopening',
    submit: 'Reopen ticket',
  },
} as const;

export type TransitionDialogProps = {
  ticket: TicketSummary;
  target: keyof typeof COPY;
  onConfirm: (values: { reason: string; note?: string }) => void;
  onCancel: () => void;
};

/**
 * Asks for the summary (Resolved) or reason (Reopened) before the ticket moves. A native modal
 * dialog: the browser keeps focus inside, closes on Escape and gives focus back afterwards.
 */
export function TransitionDialog({ ticket, target, onConfirm, onCancel }: TransitionDialogProps) {
  const id = useId();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const copy = COPY[target];
  const { register, handleSubmit, setFocus, formState } = useForm<TransitionFormValues>({
    resolver: zodResolver(transitionFormSchema),
    defaultValues: { reason: '', note: '' },
  });

  // Layout effect: it must close before the element leaves the page for focus to be given back.
  useLayoutEffect(() => {
    const dialog = dialogRef.current;
    dialog?.showModal();
    return () => dialog?.close();
  }, []);
  useEffect(() => setFocus('reason'), [setFocus]);

  const submit = handleSubmit(({ reason, note }) =>
    onConfirm({ reason, ...(note !== '' ? { note } : {}) }),
  );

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
      <form noValidate onSubmit={(event) => void submit(event)} className="flex flex-col gap-4">
        <div>
          <h2 id={`${id}-title`} className="font-display text-2xl font-light">
            {copy.title} <span className="font-mono text-xl">{ticket.easyVistaReference}</span>
          </h2>
          <p className="mt-1 break-words text-sm">{ticket.subject}</p>
          <p id={`${id}-description`} className="mt-1 text-sm text-muted-foreground">
            {copy.description}
          </p>
        </div>
        <TextAreaField
          label={copy.field}
          required
          error={formState.errors.reason?.message}
          {...register('reason')}
        />
        <TextAreaField
          label="Note (optional)"
          error={formState.errors.note?.message}
          {...register('note')}
        />
        <div className="flex justify-end gap-2">
          <Button variant="ghost" onClick={onCancel}>
            Cancel
          </Button>
          <Button type="submit" variant="primary">
            {copy.submit}
          </Button>
        </div>
      </form>
    </dialog>
  );
}
