import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { FormAlert } from '@/features/tickets/components/fields';
import { tr } from '@/lib/i18n';
import { existingToChange, PREVIEW_FILTERS, ticketsToWrite } from '../rules';
import type { DuplicateStrategy, ImportJob } from '../types';
import { Counts } from './Counts';
import { ImportRowsTable } from './ImportRowsTable';
import { StatusMappingForm } from './StatusMappingForm';

export type PreviewStepProps = {
  job: ImportJob;
  confirming: boolean;
  /** Why the last confirmation was refused. */
  error: string | null;
  onConfirm: (strategy: DuplicateStrategy) => void;
  onCancel: () => void;
};

const STRATEGIES: readonly { value: DuplicateStrategy; label: string; description: string }[] = [
  {
    value: 'SKIP',
    label: 'Leave them as they are',
    description: 'Only new tickets are imported.',
  },
  {
    value: 'UPDATE',
    label: 'Update them',
    description: 'The changes and reopenings shown below are applied.',
  },
];

/** Step 2: what the import would do, and the choices it needs. */
export function PreviewStep({ job, confirming, error, onConfirm, onCancel }: PreviewStepProps) {
  const [chosen, setChosen] = useState<DuplicateStrategy | null>(null);
  const existing = existingToChange(job);
  // With nothing to change the choice makes no difference, so it is not asked.
  const strategy = existing === 0 ? 'SKIP' : chosen;
  const writes = ticketsToWrite(job, strategy);

  return (
    <div className="flex flex-col gap-6">
      <Counts
        items={[
          { label: 'Rows', value: job.totalRows },
          { label: 'New', value: job.newTickets },
          { label: 'Reopened', value: job.reopenedTickets },
          { label: 'Changed', value: job.changedTickets },
          { label: 'Unchanged', value: job.unchangedTickets },
          { label: 'Errors', value: job.errorRows },
        ]}
      />

      {job.unknownStatuses.length > 0 ? (
        <StatusMappingForm jobId={job.id} unknownStatuses={job.unknownStatuses} />
      ) : null}

      <div className="glass-panel flex flex-col gap-4 p-6">
        {error !== null ? <FormAlert>{error}</FormAlert> : null}
        {existing > 0 ? (
          <fieldset className="flex flex-col gap-3">
            <legend className="mb-2 text-base font-medium text-foreground">
              {existing === 1
                ? '1 ticket already exists and differs from the file'
                : `${existing.toLocaleString('en')} tickets already exist and differ from the file`}
            </legend>
            {STRATEGIES.map(({ value, label, description }) => (
              <label key={value} className="flex items-start gap-2 text-sm">
                <input
                  type="radio"
                  name="duplicate-strategy"
                  className="mt-1"
                  checked={chosen === value}
                  disabled={confirming}
                  onChange={() => setChosen(value)}
                />
                <span>
                  <span className="font-medium text-foreground">{tr(label)}</span>
                  <span className="block text-muted-foreground">{tr(description)}</span>
                </span>
              </label>
            ))}
          </fieldset>
        ) : null}
        {job.errorRows > 0 ? (
          <p className="text-sm text-muted-foreground">
            {tr('Rows with errors are left out. Correct them in the file and import it again.')}
          </p>
        ) : null}
        <div className="flex flex-wrap items-center gap-3">
          <Button
            variant="primary"
            disabled={confirming || strategy === null || writes === 0}
            onClick={() => {
              if (strategy !== null) onConfirm(strategy);
            }}
          >
            {confirming
              ? 'Importing…'
              : strategy === null
                ? 'Import'
                : writes === 0
                  ? 'Nothing to import'
                  : `Import ${writes.toLocaleString('en')} ${writes === 1 ? 'ticket' : 'tickets'}`}
          </Button>
          <Button variant="ghost" disabled={confirming} onClick={onCancel}>
            Choose another file
          </Button>
        </div>
      </div>

      <ImportRowsTable
        jobId={job.id}
        filters={PREVIEW_FILTERS}
        initialFilter={job.errorRows > 0 ? 'status=INVALID' : ''}
      />
    </div>
  );
}
