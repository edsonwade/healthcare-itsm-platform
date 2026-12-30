import { zodResolver } from '@hookform/resolvers/zod';
import { ClipboardPaste, RefreshCw } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { PRIORITY_META } from '@/components/common';
import { Button } from '@/components/ui/button';
import { tr } from '@/lib/i18n';
import { useExtractText } from '../api';
import {
  PRIORITY_CODES,
  TAGS_MAX,
  TICKET_FORM_FIELDS,
  ticketFormSchema,
  type TicketFormValues,
} from '../schemas';
import { mapServerError } from '../serverErrors';
import type { Category, Tag } from '../types';
import { FormAlert, InputField, SelectField, TextAreaField } from './fields';
import { MarkdownEditor } from './MarkdownEditor';

export type TicketFormProps = {
  mode: 'register' | 'update';
  /** `quick` shows only the four required fields (Quick register). */
  variant: 'quick' | 'full';
  defaultValues: TicketFormValues;
  timeZone: string;
  /** Saves the values; a rejected ApiError is mapped onto the fields. */
  submit: (values: TicketFormValues) => Promise<void>;
  submitLabel: string;
  onCancel?: () => void;
  /** 409 on update: reload the ticket before saving again. */
  onReload?: () => void;
  categories?: readonly Category[] | undefined;
  tags?: readonly Tag[] | undefined;
  /** Extra actions in the footer (e.g. "More fields"). */
  footer?: ReactNode;
  /** Called when an image is pasted into the description editor. */
  onImagePaste?: (file: File) => void;
};

/** Ticket registration / edit form (React Hook Form + Zod, server errors mapped to fields). */
export function TicketForm({
  mode,
  variant,
  defaultValues,
  timeZone,
  submit,
  submitLabel,
  onCancel,
  onReload,
  categories,
  tags,
  footer,
  onImagePaste,
}: TicketFormProps) {
  const [formError, setFormError] = useState<string | null>(null);
  const [stale, setStale] = useState(false);
  const extractText = useExtractText();
  const {
    register,
    handleSubmit,
    setError,
    setValue,
    control,
    formState: { errors, isSubmitting },
  } = useForm<TicketFormValues>({ resolver: zodResolver(ticketFormSchema), defaultValues });

  const categoryId = useWatch({ control, name: 'categoryId' });
  const descriptionValue = useWatch({ control, name: 'description' });
  const parent = categories?.find((category) => category.id === categoryId);
  const subcategories = parent?.subcategories.filter((sub) => sub.active) ?? [];

  const onSubmit = handleSubmit(async (values) => {
    setFormError(null);
    setStale(false);
    try {
      await submit(values);
    } catch (error) {
      const mapped = mapServerError(error, TICKET_FORM_FIELDS, mode);
      const entries = Object.entries(mapped.fieldErrors) as [keyof TicketFormValues, string][];
      entries.forEach(([field, message], index) => {
        setError(field, { type: 'server', message }, { shouldFocus: index === 0 });
      });
      setFormError(mapped.formError);
      setStale(mapped.stale);
    }
  });

  const pastedTextValue = useWatch({ control, name: 'pastedText' });
  const full = variant === 'full';

  const handleExtract = async () => {
    const text = pastedTextValue.trim();
    if (text === '') return;
    const result = await extractText.mutateAsync({ text });
    if (result.easyVistaReference !== null)
      setValue('easyVistaReference', result.easyVistaReference);
    if (result.requesterName !== null) setValue('requesterName', result.requesterName);
    if (result.affectedApplication !== null)
      setValue('affectedApplication', result.affectedApplication);
    if (result.errorMessage !== null) setValue('errorMessage', result.errorMessage);
    if (result.reportedSteps !== null) setValue('description', result.reportedSteps);
  };

  return (
    <form
      noValidate
      aria-label={tr(mode === 'register' ? 'Register ticket' : 'Edit ticket')}
      onSubmit={(event) => void onSubmit(event)}
      className="flex flex-col gap-5"
    >
      {formError !== null ? (
        <FormAlert>
          {formError}
          {stale && onReload !== undefined ? (
            <Button variant="ghost" size="sm" className="ml-2" onClick={onReload}>
              <RefreshCw aria-hidden="true" className="size-4" />
              Reload ticket
            </Button>
          ) : null}
        </FormAlert>
      ) : null}

      <div className="grid gap-4 md:grid-cols-2">
        <InputField
          label="EasyVista reference"
          required
          autoComplete="off"
          spellCheck={false}
          className="font-mono"
          error={errors.easyVistaReference?.message}
          {...register('easyVistaReference')}
        />
        <SelectField
          label="Priority"
          required
          error={errors.priorityCode?.message}
          {...register('priorityCode')}
        >
          {PRIORITY_CODES.map((code) => (
            <option key={code} value={code}>
              {code} {tr(PRIORITY_META[code].label)}
            </option>
          ))}
        </SelectField>
        <div className="md:col-span-2">
          <InputField
            label="Subject"
            required
            error={errors.subject?.message}
            {...register('subject')}
          />
        </div>
        <InputField
          label="Received at"
          type="datetime-local"
          required
          hint={`${tr('Time zone:')} ${timeZone}`}
          error={errors.receivedAt?.message}
          {...register('receivedAt')}
        />
        {full ? (
          <InputField
            label="Requester"
            autoComplete="off"
            error={errors.requesterName?.message}
            {...register('requesterName')}
          />
        ) : null}
        {full ? (
          <InputField
            label="Affected application"
            autoComplete="off"
            error={errors.affectedApplication?.message}
            {...register('affectedApplication')}
          />
        ) : null}
      </div>

      {full ? (
        <>
          <div className="grid gap-4 md:grid-cols-2">
            <SelectField
              label="Category"
              error={errors.categoryId?.message}
              {...register('categoryId', {
                onChange: () => setValue('subcategoryId', ''),
              })}
            >
              <option value="">{tr('No category')}</option>
              {(categories ?? [])
                .filter((category) => category.active || category.id === defaultValues.categoryId)
                .map((category) => (
                  <option key={category.id} value={category.id}>
                    {category.name}
                  </option>
                ))}
            </SelectField>
            <SelectField
              label="Subcategory"
              disabled={subcategories.length === 0}
              error={errors.subcategoryId?.message}
              {...register('subcategoryId')}
            >
              <option value="">{tr('No subcategory')}</option>
              {subcategories.map((sub) => (
                <option key={sub.id} value={sub.id}>
                  {sub.name}
                </option>
              ))}
            </SelectField>
          </div>
          <MarkdownEditor
            label="Description"
            error={errors.description?.message}
            value={descriptionValue}
            onChange={(event) =>
              setValue('description', event.target.value, { shouldValidate: true })
            }
            {...(onImagePaste !== undefined ? { onImagePaste } : {})}
          />
          <TextAreaField
            label="Error message"
            className="font-mono"
            spellCheck={false}
            error={errors.errorMessage?.message}
            {...register('errorMessage')}
          />
          <fieldset className="flex flex-col gap-2 rounded-lg border border-border p-4">
            <legend className="px-1 text-sm font-medium text-foreground">
              {tr('Paste ticket text')}
            </legend>
            <p className="text-xs text-muted-foreground">
              {tr(
                'Paste the ticket text below and click Extract to fill the form with the proposed values. Review and correct them before saving.',
              )}
            </p>
            <TextAreaField
              label="Pasted text"
              rows={6}
              error={errors.pastedText?.message}
              {...register('pastedText')}
            />
            <div className="flex items-center gap-2">
              <Button
                type="button"
                variant="secondary"
                size="sm"
                disabled={pastedTextValue.trim() === '' || extractText.isPending}
                onClick={() => void handleExtract()}
              >
                <ClipboardPaste aria-hidden="true" className="size-4" />
                {extractText.isPending ? tr('Extracting…') : tr('Extract')}
              </Button>
              {extractText.isError ? (
                <span className="text-xs text-destructive">
                  {tr('Extraction failed. Try again.')}
                </span>
              ) : null}
              {extractText.isSuccess ? (
                <span className="text-xs text-muted-foreground">
                  {tr('Fields filled. Review them before saving.')}
                </span>
              ) : null}
            </div>
          </fieldset>
          {tags !== undefined && tags.length > 0 ? (
            <fieldset
              className="flex flex-col gap-2"
              aria-describedby={errors.tagIds !== undefined ? 'ticket-tags-error' : undefined}
            >
              <legend className="mb-1 text-sm font-medium text-foreground">
                {tr('Tags')}{' '}
                <span className="text-xs font-normal text-muted-foreground">
                  ({tr('up to')} {TAGS_MAX})
                </span>
              </legend>
              <div className="flex flex-wrap gap-2">
                {tags.map((tag) => (
                  <label
                    key={tag.id}
                    className="inline-flex cursor-pointer items-center gap-1.5 rounded-full border border-border px-2.5 py-1 text-xs font-medium has-[:checked]:bg-accent has-[:focus-visible]:ring-2 has-[:focus-visible]:ring-ring"
                  >
                    <input
                      type="checkbox"
                      value={tag.id}
                      className="size-3.5"
                      {...register('tagIds')}
                    />
                    {tag.name}
                  </label>
                ))}
              </div>
              {errors.tagIds !== undefined ? (
                <p id="ticket-tags-error" className="text-xs font-medium text-destructive">
                  {errors.tagIds.message}
                </p>
              ) : null}
            </fieldset>
          ) : null}
        </>
      ) : null}

      <div className="flex flex-wrap items-center gap-2">
        <Button type="submit" variant="primary" disabled={isSubmitting}>
          {isSubmitting ? 'Saving…' : submitLabel}
        </Button>
        {onCancel !== undefined ? (
          <Button variant="ghost" onClick={onCancel}>
            Cancel
          </Button>
        ) : null}
        {footer}
      </div>
    </form>
  );
}
