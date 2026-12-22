import { Plus, SearchCode } from 'lucide-react';
import { useState } from 'react';
import { EmptyState, ErrorState, LoadingSkeleton } from '@/components/common';
import { Button } from '@/components/ui/button';
import { isApiError } from '@/lib/api/apiError';
import { useCurrentSession, useRecordInvestigation, useTicketInvestigations } from '../api';
import { EMPTY_INVESTIGATION_FORM } from '../schemas';
import { InvestigationForm } from './InvestigationForm';
import { InvestigationList } from './InvestigationList';

export type InvestigationsTabProps = {
  ticketId: string;
  timeZone: string;
  /** OWNER or ANALYST. */
  canWrite: boolean;
  /** An archived ticket is read-only. */
  archived: boolean;
};

/**
 * Investigations panel of the ticket detail (FRONTEND_ARCHITECTURE.md: investigations tab):
 * the list with each session timer, and the form to record a new one.
 */
export function InvestigationsTab({
  ticketId,
  timeZone,
  canWrite,
  archived,
}: InvestigationsTabProps) {
  const investigations = useTicketInvestigations(ticketId);
  const current = useCurrentSession();
  const record = useRecordInvestigation(ticketId);
  const [adding, setAdding] = useState(false);
  const writable = canWrite && !archived;

  if (investigations.isPending) {
    return <LoadingSkeleton rows={4} label="Loading investigations…" />;
  }
  if (investigations.isError) {
    return (
      <ErrorState
        title="Could not load the investigations"
        description={
          isApiError(investigations.error)
            ? (investigations.error.detail ?? investigations.error.title)
            : 'Try again.'
        }
        onRetry={() => void investigations.refetch()}
      />
    );
  }

  const newButton = (
    <Button variant="primary" size="sm" onClick={() => setAdding(true)}>
      <Plus aria-hidden="true" className="size-4" />
      New investigation
    </Button>
  );

  return (
    <div className="flex flex-col gap-4">
      {writable && !adding && investigations.data.length > 0 ? (
        <div className="flex justify-end">{newButton}</div>
      ) : null}
      {adding ? (
        <InvestigationForm
          label="New investigation"
          defaultValues={EMPTY_INVESTIGATION_FORM}
          submitLabel="Record investigation"
          onSave={async (fields) => {
            await record.mutateAsync(fields);
            setAdding(false);
          }}
          onCancel={() => setAdding(false)}
        />
      ) : null}
      {investigations.data.length === 0 ? (
        adding ? null : (
          <EmptyState
            icon={SearchCode}
            title="No investigations yet"
            {...(writable
              ? {
                  description: 'Record what you check, find and do while working on this ticket.',
                  action: newButton,
                }
              : {})}
          />
        )
      ) : (
        <InvestigationList
          investigations={investigations.data}
          receivedAt={investigations.dataUpdatedAt}
          // While the current session loads (or if it fails), act as if there is none: the
          // server still refuses a second running session (409, shown on the card).
          currentSession={current.data ?? null}
          canWrite={writable}
          timeZone={timeZone}
        />
      )}
    </div>
  );
}
