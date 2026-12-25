import type { PriorityCode, TicketStatus } from '@/components/common';
import type { ArticleStatus } from '@/features/knowledge/types';

/* Search API shapes (backend SearchController under /api/v1). Instants are ISO-8601 strings. */

export type SearchSource = 'TICKET' | 'INVESTIGATION' | 'RESOLUTION' | 'ARTICLE';

/** The ticket a match belongs to. */
export type SearchHitTicket = {
  id: string;
  easyVistaReference: string;
  subject: string;
  status: TicketStatus;
  priorityCode: PriorityCode;
};

/** One row of `GET /search` (backend `SearchHitResponse`). */
export type SearchHit = {
  source: SearchSource;
  /** Id of the ticket, investigation, resolution or article. */
  id: string;
  /** A resolution has its ticket's subject. */
  title: string;
  /** Plain text around the first searched term. */
  excerpt: string | null;
  /** Ticket received, investigation or article created, ticket resolved. */
  occurredAt: string;
  categoryId: string | null;
  /** Null for an article. */
  ticket: SearchHitTicket | null;
  /** Null for anything but an article. */
  articleStatus: ArticleStatus | null;
};

/** As the API takes it; `''` is the server's order, most relevant first. */
export type SearchSort = '' | 'occurredAt,desc' | 'occurredAt,asc' | 'title,asc';

/** Search as kept in the URL search params. `page` is 1-based (the API is 0-based). */
export type SearchFilters = {
  q: string;
  /** Empty searches everywhere. */
  sources: SearchSource[];
  statuses: TicketStatus[];
  priorities: PriorityCode[];
  categoryId: string | null;
  tagId: string | null;
  /** First and last day, both included (`2026-12-15`), in the user's time zone. */
  from: string | null;
  to: string | null;
  includeArchived: boolean;
  sort: SearchSort;
  page: number;
};
