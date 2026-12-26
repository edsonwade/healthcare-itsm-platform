import { forwardRef, useId, type InputHTMLAttributes } from 'react';
import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';

export type FormFieldProps = InputHTMLAttributes<HTMLInputElement> & {
  label: string;
  /** Validation message; rendered under the input and linked with aria-describedby. */
  error?: string | undefined;
  hint?: string | undefined;
};

/** Labelled input with hint and error text wired for assistive technology. */
export const FormField = forwardRef<HTMLInputElement, FormFieldProps>(function FormField(
  { label, error, hint, className, id, ...props },
  ref,
) {
  const generatedId = useId();
  const inputId = id ?? generatedId;
  const hintId = `${inputId}-hint`;
  const errorId = `${inputId}-error`;
  const t = useT();
  const describedBy = [hint !== undefined ? hintId : null, error !== undefined ? errorId : null]
    .filter((v) => v !== null)
    .join(' ');

  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={inputId} className="text-sm font-medium text-foreground">
        {t(label)}
      </label>
      <input
        ref={ref}
        id={inputId}
        aria-invalid={error !== undefined}
        {...(describedBy !== '' ? { 'aria-describedby': describedBy } : {})}
        className={cn(
          'h-11 rounded-xl border bg-card px-3 text-sm text-foreground',
          'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background',
          error !== undefined ? 'border-destructive' : 'border-input',
          className,
        )}
        {...props}
      />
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
});
