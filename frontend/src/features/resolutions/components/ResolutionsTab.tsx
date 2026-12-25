import { ListChecks } from 'lucide-react';
import { EmptyState, ErrorState, LoadingSkeleton } from '@/components/common';
import { isApiError } from '@/lib/api/apiError';
import { useResolutionCycles } from '../api';
import { ResolutionTimeline } from './ResolutionTimeline';

/** Resolutions panel of the ticket detail (FRONTEND_ARCHITECTURE.md: resolutions tab). */
export function ResolutionsTab({ ticketId, timeZone }: { ticketId: string; timeZone: string }) {
  const cycles = useResolutionCycles(ticketId);

  if (cycles.isPending) return <LoadingSkeleton rows={4} label="Loading resolutions…" />;
  if (cycles.isError) {
    return (
      <ErrorState
        title="Could not load the resolutions"
        description={
          isApiError(cycles.error) ? (cycles.error.detail ?? cycles.error.title) : 'Try again.'
        }
        onRetry={() => void cycles.refetch()}
      />
    );
  }
  if (cycles.data.length === 0) {
    // Tickets registered before cycles were recorded (TASK-033) have none.
    return (
      <EmptyState
        icon={ListChecks}
        title="No resolution cycles"
        description="This ticket was registered before resolution cycles were recorded."
      />
    );
  }
  return (
    <ResolutionTimeline
      cycles={cycles.data}
      receivedAt={cycles.dataUpdatedAt}
      timeZone={timeZone}
    />
  );
}
