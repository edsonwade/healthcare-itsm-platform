import { Download, Lock } from 'lucide-react';
import { useState } from 'react';
import { useSearchParams } from 'react-router';
import { EmptyState, PageHeader } from '@/components/common';
import { Button } from '@/components/ui/button';
import { useCanImportExport } from '../api';
import { ExportDialog } from '../components/ExportDialog';
import { ImportWizard } from '../components/ImportWizard';

const JOB_PARAM = 'job';

/** Import and export of tickets as files; there is no connection to EasyVista (ADR-007). */
export function ImportExportPage() {
  const allowed = useCanImportExport();
  const [params, setParams] = useSearchParams();
  const [exporting, setExporting] = useState(false);
  const [exported, setExported] = useState<string | null>(null);

  return (
    <div className="flex flex-col gap-6 pt-3">
      <PageHeader
        title="Import / export"
        description="Bring in the EasyVista list from a file, or save your tickets to one."
        {...(allowed
          ? {
              actions: (
                <Button
                  onClick={() => {
                    setExported(null);
                    setExporting(true);
                  }}
                >
                  <Download aria-hidden="true" className="size-4" />
                  Export tickets
                </Button>
              ),
            }
          : {})}
      />
      {allowed ? (
        <>
          <p role="status" className="text-sm text-muted-foreground empty:hidden">
            {exported !== null ? `${exported} was exported.` : null}
          </p>
          {/* The import is in the URL: a refresh, or leaving the page, does not lose it. */}
          <ImportWizard
            jobId={params.get(JOB_PARAM)}
            onJobChange={(id) => setParams(id === null ? {} : { [JOB_PARAM]: id })}
          />
        </>
      ) : (
        <EmptyState
          icon={Lock}
          title="Only for the owner"
          description="Imports and exports hold personal data, so only the owner can use them."
        />
      )}
      {exporting ? (
        <ExportDialog
          onClose={() => setExporting(false)}
          onExported={(fileName) => {
            setExported(fileName);
            setExporting(false);
          }}
        />
      ) : null}
    </div>
  );
}
