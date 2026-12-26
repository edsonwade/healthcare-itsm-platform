import { zodResolver } from '@hookform/resolvers/zod';
import { RefreshCw, X } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Button } from '@/components/ui/button';
import {
  FormAlert,
  InputField,
  SelectField,
  TextAreaField,
} from '@/features/tickets/components/fields';
import { mapServerError } from '@/features/tickets/serverErrors';
import type { Category, Tag } from '@/features/tickets/types';
import { isApiError } from '@/lib/api/apiError';
import { tr } from '@/lib/i18n';
import {
  ARTICLE_FORM_FIELDS,
  ARTICLE_SECTIONS,
  articleFormSchema,
  articleToFormValues,
  EMPTY_FORM,
  TAGS_MAX,
  TICKETS_MAX,
  toArticleRequest,
  type ArticleFormValues,
} from '../schemas';
import type { Article, ArticleRequest, RelatedTicket } from '../types';
import { MarkdownField } from './MarkdownField';
import { TicketSearch } from './TicketSearch';

export type ArticleEditorProps = {
  /** The article being edited; none for a new one. */
  article?: Article;
  categories: readonly Category[];
  tags: readonly Tag[];
  /** Saves the article; a rejected ApiError is mapped onto the fields. */
  submit: (request: ArticleRequest) => Promise<void>;
  onCancel: () => void;
  /** 409 on an update: read the article again, giving up the changes made here. */
  onReload?: () => void;
};

/** Article form (React Hook Form + Zod), for a new article and for an existing one. */
export function ArticleEditor({
  article,
  categories,
  tags,
  submit,
  onCancel,
  onReload,
}: ArticleEditorProps) {
  const [formError, setFormError] = useState<string | null>(null);
  const [stale, setStale] = useState(false);
  const [related, setRelated] = useState<RelatedTicket[]>(article?.relatedTickets ?? []);
  const {
    register,
    handleSubmit,
    setError,
    control,
    formState: { errors, isSubmitting },
  } = useForm<ArticleFormValues>({
    resolver: zodResolver(articleFormSchema),
    defaultValues: article !== undefined ? articleToFormValues(article) : EMPTY_FORM,
  });

  const onSubmit = handleSubmit(async (values) => {
    setFormError(null);
    setStale(false);
    try {
      await submit(toArticleRequest(values, related));
    } catch (error) {
      if (!isApiError(error)) {
        setFormError('The article could not be saved. Try again.');
        return;
      }
      const mapped = mapServerError(
        error,
        ARTICLE_FORM_FIELDS,
        article === undefined ? 'register' : 'update',
      );
      const entries = Object.entries(mapped.fieldErrors) as [keyof ArticleFormValues, string][];
      entries.forEach(([field, message], index) => {
        setError(field, { type: 'server', message }, { shouldFocus: index === 0 });
      });
      setFormError(mapped.formError);
      setStale(mapped.stale);
    }
  });

  return (
    <form
      noValidate
      aria-label={article === undefined ? 'New article' : 'Edit article'}
      onSubmit={(event) => void onSubmit(event)}
      className="flex flex-col gap-5"
    >
      <InputField label="Title" required error={errors.title?.message} {...register('title')} />
      <TextAreaField
        label="Summary"
        hint="One or two sentences, shown in the list."
        error={errors.summary?.message}
        {...register('summary')}
      />
      <SelectField label="Category" error={errors.categoryId?.message} {...register('categoryId')}>
        <option value="">{tr('No category')}</option>
        {categories
          .filter((category) => category.active || category.id === article?.categoryId)
          .map((category) => (
            <option key={category.id} value={category.id}>
              {category.name}
            </option>
          ))}
      </SelectField>

      {tags.length > 0 ? (
        <fieldset
          className="flex flex-col gap-2"
          aria-describedby={errors.tagIds !== undefined ? 'article-tags-error' : undefined}
        >
          <legend className="mb-1 text-sm font-medium text-foreground">
            Tags{' '}
            <span className="text-xs font-normal text-muted-foreground">(up to {TAGS_MAX})</span>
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
            <p id="article-tags-error" className="text-xs font-medium text-destructive">
              {errors.tagIds.message}
            </p>
          ) : null}
        </fieldset>
      ) : null}

      <p className="text-sm text-muted-foreground">
        The sections below accept markdown: **bold**, *italic*, `code`, # headings, - lists, 1.
        steps, &gt; quotes, links and ``` code blocks.
      </p>
      {ARTICLE_SECTIONS.map(({ field, label }) => (
        <MarkdownField
          key={field}
          label={label}
          field={field}
          control={control}
          registration={register(field)}
          error={errors[field]?.message}
        />
      ))}

      <RelatedTicketsField
        related={related}
        sourceTicketId={article?.sourceTicketId ?? null}
        onChange={setRelated}
      />

      {formError !== null ? (
        <FormAlert>
          {formError}
          {stale && onReload !== undefined ? (
            <Button variant="ghost" size="sm" className="ml-2" onClick={onReload}>
              <RefreshCw aria-hidden="true" className="size-4" />
              Discard my changes and reload
            </Button>
          ) : null}
        </FormAlert>
      ) : null}
      <div className="flex flex-wrap items-center gap-2">
        <Button type="submit" variant="primary" disabled={isSubmitting}>
          {isSubmitting ? 'Saving…' : article === undefined ? 'Save draft' : 'Save changes'}
        </Button>
        <Button variant="ghost" disabled={isSubmitting} onClick={onCancel}>
          Cancel
        </Button>
      </div>
    </form>
  );
}

type RelatedTicketsFieldProps = {
  related: readonly RelatedTicket[];
  sourceTicketId: string | null;
  onChange: (next: RelatedTicket[]) => void;
};

function RelatedTicketsField({ related, sourceTicketId, onChange }: RelatedTicketsFieldProps) {
  return (
    <fieldset className="flex flex-col gap-3">
      <legend className="mb-1 text-sm font-medium text-foreground">
        Related tickets{' '}
        <span className="text-xs font-normal text-muted-foreground">(up to {TICKETS_MAX})</span>
      </legend>
      {related.length > 0 ? (
        <ul aria-label="Related tickets" className="flex flex-col gap-2">
          {related.map((ticket) => (
            <li
              key={ticket.id}
              className="flex items-center justify-between gap-3 rounded-lg border px-3 py-2 text-sm"
            >
              <span className="min-w-0 break-words">
                <span className="font-mono">{ticket.easyVistaReference}</span> {ticket.subject}
              </span>
              {ticket.id === sourceTicketId ? (
                <span className="shrink-0 text-xs text-muted-foreground">
                  {tr('Source ticket')}
                </span>
              ) : (
                <Button
                  size="sm"
                  variant="ghost"
                  aria-label={`Remove ${ticket.easyVistaReference}`}
                  onClick={() => onChange(related.filter(({ id }) => id !== ticket.id))}
                >
                  <X aria-hidden="true" className="size-4" />
                </Button>
              )}
            </li>
          ))}
        </ul>
      ) : null}
      <TicketSearch
        actionLabel="Add"
        isDisabled={(ticket) =>
          related.length >= TICKETS_MAX || related.some(({ id }) => id === ticket.id)
        }
        onPick={({ id, easyVistaReference, subject, status }) =>
          onChange([...related, { id, easyVistaReference, subject, status }])
        }
      />
    </fieldset>
  );
}
