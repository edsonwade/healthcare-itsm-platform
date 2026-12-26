import { ChevronLeft, ChevronRight, RotateCcw } from 'lucide-react';
import { Link, useSearchParams } from 'react-router';
import { EmptyState, ErrorState, LoadingSkeleton, PageHeader } from '@/components/common';
import { Button } from '@/components/ui/button';
import { useUserTimeZone } from '@/features/tickets/api';
import { textLinkClass } from '@/features/tickets/components/linkStyles';
import type { PageResponse } from '@/features/tickets/types';
import { isApiError } from '@/lib/api/apiError';
import { tr } from '@/lib/i18n';
import { useReopenedTickets } from '../api';
import { ReopenedTicketCard } from '../components/ReopenedTicketCard';
import type { ReopenedTicket } from '../types';

/** 1-based page of the URL; anything that is not a page number is page 1. */
function parsePage(value: string | null): number {
  return value !== null && /^\d{1,6}$/.test(value) ? Math.max(1, Number(value)) : 1;
}

/** Reopened tickets (Doc §3.7), latest reopening first; the page number lives in the URL. */
export function ReopenedTicketsPage() {
  const [params, setParams] = useSearchParams();
  const pageNumber = parsePage(params.get('page'));
  const query = useReopenedTickets(pageNumber);

  return (
    <div className="flex flex-col gap-6 pt-3">
      <PageHeader
        title="Reopened tickets"
        description="Tickets that came back after a resolution, whatever their status is now. Latest reopening first."
      />
      {query.isPending ? (
        <LoadingSkeleton rows={5} label="Loading reopened tickets…" />
      ) : query.isError ? (
        <ErrorState
          title="Could not load the reopened tickets"
          description={
            isApiError(query.error) ? (query.error.detail ?? query.error.title) : 'Try again.'
          }
          onRetry={() => void query.refetch()}
        />
      ) : (
        <Results
          page={query.data}
          pageNumber={pageNumber}
          onPage={(next) => setParams(next > 1 ? { page: String(next) } : {})}
        />
      )}
    </div>
  );
}

type ResultsProps = {
  page: PageResponse<ReopenedTicket>;
  pageNumber: number;
  onPage: (page: number) => void;
};

function Results({ page, pageNumber, onPage }: ResultsProps) {
  const timeZone = useUserTimeZone();

  if (page.totalElements === 0) {
    return (
      <EmptyState
        icon={RotateCcw}
        title="No reopened tickets"
        description="A ticket appears here once it is reopened after being resolved."
        action={
          <Link to="/tickets" className={textLinkClass}>
            {tr('See all tickets')}
          </Link>
        }
      />
    );
  }
  return (
    <>
      {page.content.length > 0 ? (
        <ul aria-label="Reopened tickets" className="flex flex-col gap-4">
          {page.content.map((ticket) => (
            <li key={ticket.ticketId}>
              <ReopenedTicketCard ticket={ticket} timeZone={timeZone} />
            </li>
          ))}
        </ul>
      ) : (
        // A page past the end, from an old link or a hand-edited address.
        <EmptyState icon={RotateCcw} title="Nothing on this page" />
      )}
      <nav
        aria-label="Pagination"
        className="flex flex-wrap items-center justify-between gap-3 text-sm"
      >
        <p className="text-muted-foreground" aria-live="polite">
          Page {page.page + 1} of {page.totalPages} · {page.totalElements}{' '}
          {page.totalElements === 1 ? 'ticket' : 'tickets'}
        </p>
        <div className="flex gap-2">
          <Button
            size="sm"
            variant="ghost"
            disabled={pageNumber <= 1}
            onClick={() => onPage(Math.min(pageNumber - 1, page.totalPages))}
          >
            <ChevronLeft aria-hidden="true" className="size-4" />
            Previous
          </Button>
          <Button
            size="sm"
            variant="ghost"
            disabled={pageNumber >= page.totalPages}
            onClick={() => onPage(pageNumber + 1)}
          >
            Next
            <ChevronRight aria-hidden="true" className="size-4" />
          </Button>
        </div>
      </nav>
    </>
  );
}
