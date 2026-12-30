import { ClipboardCheck, ExternalLink, FileText, Info, TicketIcon } from 'lucide-react';
import { useId } from 'react';
import { Link } from 'react-router';
import { EmptyState, ErrorState, LoadingSkeleton } from '@/components/common';
import { BADGE_BASE } from '@/components/common/statusMeta';
import { isApiError } from '@/lib/api/apiError';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { useAnalysisChecklist } from '../api';
import type { AnalysisCheckItem } from '../types';

/**
 * Problem summary and analysis checklist (TASK-055). Each item shows where it comes from (AC-1).
 * Without similar tickets it says so (AC-2). Informational only (AC-3). No outside service (AC-4).
 */
export function AnalysisChecklistPanel({ ticketId }: { ticketId: string }) {
  const headingId = useId();
  const checklist = useAnalysisChecklist(ticketId);
  return (
    <section aria-labelledby={headingId} className="flex flex-col gap-3 border-t pt-6">
      <div className="flex flex-wrap items-center gap-2">
        <h2 id={headingId} className="text-sm font-medium text-foreground">
          {tr('Analysis checklist')}
        </h2>
        <span className={cn(BADGE_BASE, 'border-border bg-muted text-foreground')}>
          <Info aria-hidden="true" className="size-3.5 shrink-0" />
          {tr('For reference only')}
        </span>
      </div>
      {checklist.isPending ? (
        <LoadingSkeleton rows={3} label="Building analysis checklist…" />
      ) : checklist.isError ? (
        <ErrorState
          title="Could not build the analysis checklist"
          description={
            isApiError(checklist.error)
              ? (checklist.error.detail ?? checklist.error.title)
              : 'Try again.'
          }
          onRetry={() => void checklist.refetch()}
        />
      ) : checklist.data.items.length === 0 ? (
        <EmptyState
          icon={ClipboardCheck}
          title="No checks to suggest"
          description="There is not enough data on this ticket to build a checklist."
        />
      ) : (
        <div className="flex flex-col gap-3">
          <p className="text-sm text-muted-foreground">{checklist.data.problemSummary}</p>
          <ol aria-labelledby={headingId} className="flex flex-col gap-2">
            {checklist.data.items.map((item, index) => (
              <CheckItemRow key={index} item={item} />
            ))}
          </ol>
        </div>
      )}
    </section>
  );
}

function SourceIcon({ sourceType }: { sourceType: AnalysisCheckItem['sourceType'] }) {
  switch (sourceType) {
    case 'TICKET':
      return <TicketIcon aria-hidden="true" className="size-3.5 shrink-0 text-muted-foreground" />;
    case 'ARTICLE':
      return <FileText aria-hidden="true" className="size-3.5 shrink-0 text-muted-foreground" />;
    default:
      return (
        <ClipboardCheck aria-hidden="true" className="size-3.5 shrink-0 text-muted-foreground" />
      );
  }
}

function SourceLink({ item }: { item: AnalysisCheckItem }) {
  if (item.sourceType === 'TICKET' && item.sourceId !== null) {
    return (
      <Link
        to={`/tickets/${item.sourceId}`}
        className="inline-flex items-center gap-1 text-xs text-accent hover:underline"
      >
        {item.sourceLabel}
        <ExternalLink aria-hidden="true" className="size-3" />
      </Link>
    );
  }
  if (item.sourceType === 'ARTICLE' && item.sourceId !== null) {
    return (
      <Link
        to={`/knowledge/${item.sourceId}`}
        className="inline-flex items-center gap-1 text-xs text-accent hover:underline"
      >
        {item.sourceLabel}
        <ExternalLink aria-hidden="true" className="size-3" />
      </Link>
    );
  }
  return <span className="text-xs text-muted-foreground">{item.sourceLabel}</span>;
}

function CheckItemRow({ item }: { item: AnalysisCheckItem }) {
  return (
    <li className="glass-panel flex items-start gap-3 p-3">
      <SourceIcon sourceType={item.sourceType} />
      <div className="flex min-w-0 flex-col gap-1">
        <p className="text-sm text-foreground">{item.text}</p>
        <SourceLink item={item} />
      </div>
    </li>
  );
}
