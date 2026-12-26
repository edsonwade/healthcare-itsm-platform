import {
  forwardRef,
  useId,
  type ReactNode,
  type SelectHTMLAttributes,
  type TextareaHTMLAttributes,
  type InputHTMLAttributes,
} from 'react';
import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';

/*
 * Labelled form controls with hint and error text wired for assistive technology
 * (aria-invalid + aria-describedby), in the same shape as the auth FormField.
 */

type ShellProps = {
  label: string;
  error?: string | undefined;
  hint?: string | undefined;
  required?: boolean | undefined;
  id: string;
  children: (describedBy: string | undefined) => ReactNode;
};

function FieldShell({ label, error, hint, required, id, children }: ShellProps) {
  const hintId = `${id}-hint`;
  const errorId = `${id}-error`;
  const t = useT();
  const describedBy =
    [hint !== undefined ? hintId : null, error !== undefined ? errorId : null]
      .filter((value) => value !== null)
      .join(' ') || undefined;
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className="text-sm font-medium text-foreground">
        {t(label)}
        {required === true ? (
          <span aria-hidden="true" className="ml-0.5 text-destructive">
            *
          </span>
        ) : null}
      </label>
      {children(describedBy)}
      {hint !== undefined ? (
        <p id={hintId} className="text-xs text-muted-foreground">
          {t(hint)}
        </p>
      ) : null}
      {error !== undefined ? (
        <p id={errorId} className="text-xs font-medium text-destructive">
          {t(error)}
        </p>
      ) : null}
    </div>
  );
}

const controlClass = (error: string | undefined, className?: string) =>
  cn(
    'rounded-xl border bg-card px-3 text-sm text-foreground',
    'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background',
    'disabled:opacity-60',
    error !== undefined ? 'border-destructive' : 'border-input',
    className,
  );

type Common = { label: string; error?: string | undefined; hint?: string | undefined };

export const InputField = forwardRef<
  HTMLInputElement,
  InputHTMLAttributes<HTMLInputElement> & Common
>(function InputField({ label, error, hint, className, id, required, ...props }, ref) {
  const generated = useId();
  const inputId = id ?? generated;
  return (
    <FieldShell label={label} error={error} hint={hint} required={required} id={inputId}>
      {(describedBy) => (
        <input
          ref={ref}
          id={inputId}
          aria-invalid={error !== undefined}
          aria-required={required}
          {...(describedBy !== undefined ? { 'aria-describedby': describedBy } : {})}
          className={controlClass(error, cn('h-11', className))}
          {...props}
        />
      )}
    </FieldShell>
  );
});

export const TextAreaField = forwardRef<
  HTMLTextAreaElement,
  TextareaHTMLAttributes<HTMLTextAreaElement> & Common
>(function TextAreaField({ label, error, hint, className, id, required, ...props }, ref) {
  const generated = useId();
  const inputId = id ?? generated;
  return (
    <FieldShell label={label} error={error} hint={hint} required={required} id={inputId}>
      {(describedBy) => (
        <textarea
          ref={ref}
          id={inputId}
          aria-invalid={error !== undefined}
          aria-required={required}
          {...(describedBy !== undefined ? { 'aria-describedby': describedBy } : {})}
          className={controlClass(error, cn('min-h-24 py-2', className))}
          {...props}
        />
      )}
    </FieldShell>
  );
});

export const SelectField = forwardRef<
  HTMLSelectElement,
  SelectHTMLAttributes<HTMLSelectElement> & Common
>(function SelectField({ label, error, hint, className, id, required, children, ...props }, ref) {
  const generated = useId();
  const inputId = id ?? generated;
  return (
    <FieldShell label={label} error={error} hint={hint} required={required} id={inputId}>
      {(describedBy) => (
        <select
          ref={ref}
          id={inputId}
          aria-invalid={error !== undefined}
          aria-required={required}
          {...(describedBy !== undefined ? { 'aria-describedby': describedBy } : {})}
          className={controlClass(error, cn('h-11', className))}
          {...props}
        >
          {children}
        </select>
      )}
    </FieldShell>
  );
});

/** Form-level message (ProblemDetail detail), announced as an alert. */
export function FormAlert({ children }: { children: ReactNode }) {
  return (
    <p
      role="alert"
      className="rounded-xl border border-destructive/40 px-3 py-2 text-sm text-destructive"
    >
      {children}
    </p>
  );
}
