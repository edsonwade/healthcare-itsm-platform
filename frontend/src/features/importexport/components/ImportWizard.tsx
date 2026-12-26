import { useQueryClient } from '@tanstack/react-query';
import { useEffect, useRef } from 'react';
import { ErrorState, LoadingSkeleton } from '@/components/common';
import { Button } from '@/components/ui/button';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { errorText, useConfirmImport, useImportJob } from '../api';
import { isImporting, RESULT_FILTERS } from '../rules';
import type { ImportJob } from '../types';
import { Counts } from './Counts';
import { ImportRowsTable } from './ImportRowsTable';
import { PreviewStep } from './PreviewStep';
import { UploadStep } from './UploadStep';

const STEPS = ['Choose a file', 'Review', 'Result'] as const;

function Steps({ current }: { current: number }) {
  return (
    <ol aria-label="Import steps" className="flex flex-wrap gap-x-6 gap-y-2 text-sm">
      {STEPS.map((step, index) => (
        <li
          key={step}
          {...(index === current ? { 'aria-current': 'step' as const } : {})}
          className={cn(
            index === current ? 'font-medium text-foreground' : 'text-muted-foreground',
          )}
        >
          {index + 1}. {tr(step)}
        </li>
      ))}
    </ol>
  );
}

export type ImportWizardProps = {
  /** The import being reviewed or followed, or null to start one. Kept in the URL by the page. */
  jobId: string | null;
  onJobChange: (id: string | null) => void;
};

/** Import of the EasyVista list: choose a file, review what it would do, confirm, see the result. */
export function ImportWizard({ jobId, onJobChange }: ImportWizardProps) {
  if (jobId === null) {
    return (
      <div className="flex flex-col gap-4">
        <Steps current={0} />
        <UploadStep onPreviewed={onJobChange} />
      </div>
    );
  }
  return <ImportInProgress key={jobId} jobId={jobId} onRestart={() => onJobChange(null)} />;
}

function ImportInProgress({ jobId, onRestart }: { jobId: string; onRestart: () => void }) {
  const confirm = useConfirmImport(jobId);
  const query = useImportJob(jobId, confirm.isPending);
  useRefreshTicketsWhenImported(query.data);

  if (query.isPending) return <LoadingSkeleton rows={4} label="Loading the import…" />;
  if (query.data === undefined) {
    return (
      <div className="flex flex-col items-start gap-4">
        <ErrorState
          title="The import could not be loaded"
          description={errorText(query.error)}
          onRetry={() => void query.refetch()}
        />
        <Button variant="ghost" onClick={onRestart}>
          Choose another file
        </Button>
      </div>
    );
  }

  const job = query.data;
  const previewed = job.status === 'PREVIEWED';
  return (
    <div className="flex flex-col gap-4">
      <Steps current={previewed ? 1 : 2} />
      <h2 className="break-all font-mono text-sm text-foreground">{job.fileName}</h2>
      {previewed ? (
        <PreviewStep
          job={job}
          confirming={confirm.isPending}
          // A request cut off half way is no failure: then the import is running, not PREVIEWED.
          error={confirm.isError ? errorText(confirm.error) : null}
          onConfirm={(strategy) => confirm.mutate(strategy)}
          onCancel={onRestart}
        />
      ) : isImporting(job) ? (
        <Progress job={job} />
      ) : (
        <Result job={job} onRestart={onRestart} />
      )}
    </div>
  );
}

/** Also when the end is learned by asking, not from the confirm request. */
function useRefreshTicketsWhenImported(job: ImportJob | undefined) {
  const queryClient = useQueryClient();
  const wasImporting = useRef(false);
  const importing = job !== undefined && isImporting(job);
  useEffect(() => {
    if (wasImporting.current && !importing) {
      void queryClient.invalidateQueries();
    }
    wasImporting.current = importing;
  }, [importing, queryClient]);
}

function Progress({ job }: { job: ImportJob }) {
  const done = Math.min(job.importedRows + job.skippedRows, job.validRows);
  return (
    <div className="glass-panel flex max-w-2xl flex-col gap-3 p-6">
      <p className="text-base font-medium text-foreground" role="status">
        {tr('Importing the tickets…')}
      </p>
      <progress
        aria-label="Rows imported"
        className="h-2 w-full accent-primary"
        max={job.validRows}
        value={done}
      />
      <p className="text-sm tabular-nums text-muted-foreground">
        {done.toLocaleString('en')} of {job.validRows.toLocaleString('en')} rows, counted in groups
        of 500. You can leave this page: the import goes on.
      </p>
    </div>
  );
}

function Result({ job, onRestart }: { job: ImportJob; onRestart: () => void }) {
  return (
    <div className="flex flex-col gap-6">
      <p role="status" className="text-base font-medium text-foreground">
        {job.status === 'COMPLETED'
          ? 'The import has finished.'
          : 'The import stopped before the end. Import the file again: tickets already stored are not repeated.'}
      </p>
      <Counts
        items={[
          { label: 'Rows', value: job.totalRows },
          { label: 'Imported', value: job.importedRows },
          { label: 'Skipped', value: job.skippedRows },
          { label: 'Failed', value: job.failedRows },
          { label: 'Errors', value: job.errorRows },
        ]}
      />
      <div>
        <Button onClick={onRestart}>Import another file</Button>
      </div>
      <ImportRowsTable
        jobId={job.id}
        filters={RESULT_FILTERS}
        initialFilter={job.failedRows > 0 ? 'status=FAILED' : ''}
      />
    </div>
  );
}
