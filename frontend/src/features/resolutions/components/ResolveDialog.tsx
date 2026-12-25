import { zodResolver } from '@hookform/resolvers/zod';
import { useEffect, useId, useLayoutEffect, useRef, useState } from 'react';
import { useForm } from 'react-hook-form';
import { Button } from '@/components/ui/button';
import {
  NOTE_MAX,
  REASON_MAX,
  transitionFormSchema,
  type TransitionFormValues,
} from '@/features/kanban/schemas';
import { FormAlert, TextAreaField } from '@/features/tickets/components/fields';
import type { Ticket } from '@/features/tickets/types';
import { isApiError } from '@/lib/api/apiError';
import { useResolveTicket } from '../api';

export type ResolveDialogProps = {
  ticket: Pick<Ticket, 'id' | 'easyVistaReference' | 'subject' | 'version'>;
  onResolved: () => void;
  onCancel: () => void;
};

/**
 * Asks for the resolution summary and resolves the ticket. It stays open until the server accepts,
 * so a refusal is shown here and the text is not lost. A native modal dialog: the browser keeps
 * focus inside and closes on Escape.
 */
export function ResolveDialog({ ticket, onResolved, onCancel }: ResolveDialogProps) {
  const id = useId();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const [formError, setFormError] = useState<string | null>(null);
  const resolve = useResolveTicket(ticket.id);
  const { register, handleSubmit, setError, setFocus, formState } = useForm<TransitionFormValues>({
    resolver: zodResolver(transitionFormSchema),
    defaultValues: { reason: '', note: '' },
  });
  const pending = formState.isSubmitting;

  // Layout effect: it must close before the element leaves the page for focus to be given back.
  useLayoutEffect(() => {
    const dialog = dialogRef.current;
    dialog?.showModal();
    return () => dialog?.close();
  }, []);
  useEffect(() => setFocus('reason'), [setFocus]);

  const submit = handleSubmit(async ({ reason, note }) => {
    setFormError(null);
    try {
      await resolve.mutateAsync({
        reason,
        version: ticket.version,
        ...(note !== '' ? { note } : {}),
      });
    } catch (failure) {
      if (!isApiError(failure)) {
        setFormError('The ticket could not be resolved. Try again.');
        return;
      }
      let mapped = 0;
      failure.errors.forEach(({ field, message }) => {
        if (field === 'reason' || field === 'note') {
          setError(field, { type: 'server', message });
          mapped += 1;
        }
      });
      setFormError(
        failure.status === 400 && mapped > 0
          ? 'Some fields need attention.'
          : (failure.detail ?? failure.title),
      );
      return;
    }
    onResolved();
  });

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={`${id}-title`}
      aria-describedby={`${id}-description`}
      onCancel={(event) => {
        event.preventDefault();
        if (!pending) onCancel();
      }}
      className="w-full max-w-lg rounded-xl border border-border bg-background p-6 text-foreground backdrop:bg-black/50"
    >
      <form noValidate onSubmit={(event) => void submit(event)} className="flex flex-col gap-4">
        <div>
          <h2 id={`${id}-title`} className="font-display text-2xl font-light">
            Resolve <span className="font-mono text-xl">{ticket.easyVistaReference}</span>
          </h2>
          <p className="mt-1 break-words text-sm">{ticket.subject}</p>
          <p id={`${id}-description`} className="mt-1 text-sm text-muted-foreground">
            Summarize how it was solved. This closes the open cycle and records its duration and SLA
            outcome. A recorded resolution is never changed.
          </p>
        </div>
        {formError !== null ? <FormAlert>{formError}</FormAlert> : null}
        <TextAreaField
          label="Resolution summary"
          required
          maxLength={REASON_MAX}
          error={formState.errors.reason?.message}
          {...register('reason')}
        />
        <TextAreaField
          label="Note (optional)"
          hint="Kept in the status history."
          maxLength={NOTE_MAX}
          error={formState.errors.note?.message}
          {...register('note')}
        />
        <div className="flex justify-end gap-2">
          <Button variant="ghost" disabled={pending} onClick={onCancel}>
            Cancel
          </Button>
          <Button type="submit" variant="primary" disabled={pending}>
            {pending ? 'Resolving…' : 'Resolve ticket'}
          </Button>
        </div>
      </form>
    </dialog>
  );
}
