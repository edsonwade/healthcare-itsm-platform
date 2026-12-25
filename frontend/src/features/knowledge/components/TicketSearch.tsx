import { Search } from 'lucide-react';
import { useState } from 'react';
import { ErrorState, LoadingSkeleton, StatusBadge } from '@/components/common';
import { Button } from '@/components/ui/button';
import { InputField } from '@/features/tickets/components/fields';
import { SEARCH_MAX } from '@/features/tickets/schemas';
import type { TicketSummary } from '@/features/tickets/types';
import { isApiError } from '@/lib/api/apiError';
import { useTicketSearch } from '../api';

export type TicketSearchProps = {
  /** Only resolved tickets, listed right away; otherwise nothing is listed before a search. */
  resolvedOnly?: boolean;
  /** Verb of the button of each result, e.g. "Add" (its accessible name adds the reference). */
  actionLabel: string;
  onPick: (ticket: TicketSummary) => void;
  isDisabled: (ticket: TicketSummary) => boolean;
};

/**
 * Finds a ticket by reference or subject and hands it over. It is not a form element, because it is
 * also used inside the article form: Enter searches and does not submit that form.
 */
export function TicketSearch({
  resolvedOnly = false,
  actionLabel,
  onPick,
  isDisabled,
}: TicketSearchProps) {
  const [text, setText] = useState('');
  const [query, setQuery] = useState<string | null>(resolvedOnly ? '' : null);
  const tickets = useTicketSearch(query, resolvedOnly);
  const search = () => {
    const next = text.trim();
    setQuery(next === '' && !resolvedOnly ? null : next);
  };

  return (
    <div role="search" aria-label="Find a ticket" className="flex flex-col gap-3">
      <div className="flex items-end gap-2">
        <div className="min-w-0 flex-1">
          <InputField
            label="Ticket reference or subject"
            type="search"
            maxLength={SEARCH_MAX}
            value={text}
            onChange={(event) => setText(event.target.value)}
            onKeyDown={(event) => {
              if (event.key !== 'Enter') return;
              event.preventDefault();
              search();
            }}
          />
        </div>
        <Button onClick={search}>
          <Search aria-hidden="true" className="size-4" />
          Find
        </Button>
      </div>

      {query === null ? null : tickets.isPending ? (
        <LoadingSkeleton rows={3} label="Loading tickets…" />
      ) : tickets.isError ? (
        <ErrorState
          title="Could not load the tickets"
          description={
            isApiError(tickets.error) ? (tickets.error.detail ?? tickets.error.title) : 'Try again.'
          }
          onRetry={() => void tickets.refetch()}
        />
      ) : tickets.data.content.length === 0 ? (
        <p role="status" className="text-sm text-muted-foreground">
          {resolvedOnly ? 'No resolved ticket found.' : 'No ticket found.'}
        </p>
      ) : (
        <>
          <ul
            aria-label="Tickets found"
            className="flex max-h-72 flex-col gap-2 overflow-y-auto p-1"
          >
            {tickets.data.content.map((ticket) => (
              <li
                key={ticket.id}
                className="flex items-center justify-between gap-3 rounded-lg border px-3 py-2"
              >
                <div className="min-w-0">
                  <p className="flex flex-wrap items-center gap-2">
                    <span className="font-mono text-sm">{ticket.easyVistaReference}</span>
                    <StatusBadge status={ticket.status} />
                  </p>
                  <p className="break-words text-sm text-muted-foreground">{ticket.subject}</p>
                </div>
                <Button
                  size="sm"
                  variant="ghost"
                  aria-label={`${actionLabel} ${ticket.easyVistaReference}`}
                  disabled={isDisabled(ticket)}
                  onClick={() => onPick(ticket)}
                >
                  {actionLabel}
                </Button>
              </li>
            ))}
          </ul>
          {tickets.data.totalElements > tickets.data.content.length ? (
            <p className="text-xs text-muted-foreground">
              Showing {tickets.data.content.length} of {tickets.data.totalElements}. Search to
              narrow the list.
            </p>
          ) : null}
        </>
      )}
    </div>
  );
}
