import { FileSearch } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Button } from '@/components/ui/button';
import { useUserTimeZone } from '@/features/tickets/api';
import { FormAlert, InputField } from '@/features/tickets/components/fields';
import { tr } from '@/lib/i18n';
import { errorText, usePreviewImport } from '../api';
import { ACCEPTED_FILES, fileProblem } from '../rules';

/** Step 1: choose the file. Uploading it only previews; no ticket is changed. */
export function UploadStep({ onPreviewed }: { onPreviewed: (id: string) => void }) {
  const userTimeZone = useUserTimeZone();
  const preview = usePreviewImport();
  const [file, setFile] = useState<File | null>(null);
  const [timeZone, setTimeZone] = useState(userTimeZone);
  const [problem, setProblem] = useState<string | null>(null);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    const found = file === null ? 'Choose a file.' : fileProblem(file);
    setProblem(found);
    if (file === null || found !== null) return;
    preview.mutate(
      { file, timeZone: timeZone.trim() },
      { onSuccess: (job) => onPreviewed(job.id) },
    );
  };

  return (
    <form
      onSubmit={submit}
      noValidate
      aria-label="Choose a file"
      className="glass-panel flex max-w-2xl flex-col gap-5 p-6"
    >
      {preview.isError ? <FormAlert>{errorText(preview.error)}</FormAlert> : null}
      <InputField
        type="file"
        label="File"
        required
        accept={ACCEPTED_FILES}
        className="py-2"
        hint="CSV, Excel (.xlsx, first sheet) or JSON, with the column titles of the EasyVista list. Up to 10 MB and 20,000 rows."
        error={problem ?? undefined}
        onChange={(event) => {
          setFile(event.target.files?.[0] ?? null);
          setProblem(null);
          preview.reset();
        }}
      />
      <InputField
        label="Time zone of the dates in the file"
        required
        value={timeZone}
        hint="For example Europe/Lisbon."
        onChange={(event) => setTimeZone(event.target.value)}
      />
      <div className="flex flex-wrap items-center gap-3">
        <Button
          type="submit"
          variant="primary"
          disabled={preview.isPending || timeZone.trim() === ''}
        >
          <FileSearch aria-hidden="true" className="size-4" />
          {preview.isPending ? 'Reading the file…' : 'Preview'}
        </Button>
        <p className="text-sm text-muted-foreground">
          {tr('Nothing is imported until you confirm.')}
        </p>
      </div>
    </form>
  );
}
