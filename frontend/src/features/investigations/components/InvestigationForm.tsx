import { zodResolver } from '@hookform/resolvers/zod';
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { Button } from '@/components/ui/button';
import { FormAlert, InputField, TextAreaField } from '@/features/tickets/components/fields';
import { isApiError } from '@/lib/api/apiError';
import {
  FORM_FIELDS,
  formToFields,
  investigationFormSchema,
  TEXT_FIELDS,
  TEXT_MAX,
  TITLE_MAX,
  type InvestigationFormValues,
} from '../schemas';
import type { InvestigationFields } from '../types';

export type InvestigationFormProps = {
  /** Accessible name of the form ("New investigation", "Edit …"). */
  label: string;
  defaultValues: InvestigationFormValues;
  submitLabel: string;
  /** Saves the fields; a rejected promise is shown on the form. */
  onSave: (fields: InvestigationFields) => Promise<unknown>;
  onCancel: () => void;
};

type FieldName = (typeof FORM_FIELDS)[number];
const isFormField = (field: string): field is FieldName =>
  (FORM_FIELDS as readonly string[]).includes(field);

/**
 * Investigation fields of Doc §3.5 (title required, the rest free text). Server validation errors
 * go to their fields; the ProblemDetail `detail` (e.g. 409 "no resolution cycle", "changed since
 * it was read") is shown as the form alert, so nothing is hidden.
 */
export function InvestigationForm({
  label,
  defaultValues,
  submitLabel,
  onSave,
  onCancel,
}: InvestigationFormProps) {
  const [formError, setFormError] = useState<string | null>(null);
  const { register, handleSubmit, setError, setFocus, formState } =
    useForm<InvestigationFormValues>({
      resolver: zodResolver(investigationFormSchema),
      defaultValues,
    });

  useEffect(() => setFocus('title'), [setFocus]);

  const submit = handleSubmit(async (values) => {
    setFormError(null);
    try {
      await onSave(formToFields(values));
    } catch (failure) {
      if (!isApiError(failure)) {
        setFormError('The investigation could not be saved. Try again.');
        return;
      }
      let mapped = 0;
      failure.errors.forEach(({ field, message }) => {
        if (isFormField(field)) {
          setError(field, { type: 'server', message });
          mapped += 1;
        }
      });
      setFormError(
        failure.status === 400 && mapped > 0
          ? 'Some fields need attention.'
          : (failure.detail ?? failure.title),
      );
    }
  });

  return (
    <form
      noValidate
      aria-label={label}
      onSubmit={(event) => void submit(event)}
      className="glass-panel flex flex-col gap-4 p-4"
    >
      {formError !== null ? <FormAlert>{formError}</FormAlert> : null}
      <InputField
        label="Title"
        required
        maxLength={TITLE_MAX}
        error={formState.errors.title?.message}
        {...register('title')}
      />
      <div className="grid gap-4 lg:grid-cols-2">
        {TEXT_FIELDS.map((field) => (
          <TextAreaField
            key={field.name}
            label={field.label}
            maxLength={TEXT_MAX}
            error={formState.errors[field.name]?.message}
            {...register(field.name)}
          />
        ))}
      </div>
      <div className="flex justify-end gap-2">
        <Button variant="ghost" onClick={onCancel}>
          Cancel
        </Button>
        <Button type="submit" variant="primary" disabled={formState.isSubmitting}>
          {formState.isSubmitting ? 'Saving…' : submitLabel}
        </Button>
      </div>
    </form>
  );
}
