import { Eye, EyeOff } from 'lucide-react';
import { useId, useState } from 'react';
import { useWatch, type Control, type UseFormRegisterReturn } from 'react-hook-form';
import { Button } from '@/components/ui/button';
import { TextAreaField } from '@/features/tickets/components/fields';
import { tr } from '@/lib/i18n';
import type { ArticleFormValues } from '../schemas';
import type { ArticleTextField } from '../types';
import { Markdown } from './Markdown';

export type MarkdownFieldProps = {
  label: string;
  field: ArticleTextField;
  control: Control<ArticleFormValues>;
  registration: UseFormRegisterReturn;
  error: string | undefined;
};

/** A text section with a live preview below it, shown on demand. */
export function MarkdownField({ label, field, control, registration, error }: MarkdownFieldProps) {
  const previewId = useId();
  const [previewing, setPreviewing] = useState(false);
  const Icon = previewing ? EyeOff : Eye;
  return (
    <div className="flex flex-col gap-2">
      <TextAreaField label={label} rows={5} error={error} {...registration} />
      <Button
        size="sm"
        variant="ghost"
        className="self-start"
        aria-label={`Preview ${label.toLowerCase()}`}
        aria-expanded={previewing}
        aria-controls={previewId}
        onClick={() => setPreviewing((shown) => !shown)}
      >
        <Icon aria-hidden="true" className="size-4" />
        Preview
      </Button>
      <div id={previewId} hidden={!previewing}>
        {previewing ? <Preview label={label} field={field} control={control} /> : null}
      </div>
    </div>
  );
}

function Preview({
  label,
  field,
  control,
}: Pick<MarkdownFieldProps, 'label' | 'field' | 'control'>) {
  const source = useWatch({ control, name: field });
  return (
    <section aria-label={`${label} preview`} className="rounded-xl border border-dashed p-3">
      {source.trim() === '' ? (
        <p className="text-sm text-muted-foreground">{tr('Nothing to preview.')}</p>
      ) : (
        <Markdown source={source} />
      )}
    </section>
  );
}
