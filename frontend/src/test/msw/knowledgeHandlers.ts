import type { Article, ArticleSummary } from '@/features/knowledge/types';
import { CATEGORY_NETWORK, TAG_URGENT, TICKET_ID } from './ticketHandlers';

/* Knowledge fixtures for component tests, shaped like the backend responses (TASK-037). */

export const ARTICLE_ID = '00000000-0000-4000-8000-0000000000a1';
export const ARTICLE_ID_2 = '00000000-0000-4000-8000-0000000000a2';

/** A draft created from ticket EV-1001. */
export const articleFixture = (overrides: Partial<Article> = {}): Article => ({
  id: ARTICLE_ID,
  title: 'VPN drops every hour',
  summary: 'Raised the rekey timer.',
  problem: 'The VPN client disconnects.\n\nERR_TUNNEL_CLOSED',
  symptoms: null,
  rootCause: 'Rekey interval **too short**.',
  technicalEnvironment: null,
  troubleshootingSteps: '1. Read the gateway logs\n2. Compare the timers',
  solution: 'New gateway profile.',
  workaround: null,
  categoryId: CATEGORY_NETWORK,
  sourceTicketId: TICKET_ID,
  status: 'DRAFT',
  publishedAt: null,
  tagIds: [TAG_URGENT],
  relatedTickets: [
    {
      id: TICKET_ID,
      easyVistaReference: 'EV-1001',
      subject: 'VPN drops every hour',
      status: 'RESOLVED',
    },
  ],
  createdAt: '2026-12-16T09:00:00Z',
  createdBy: 'owner',
  updatedAt: '2026-12-16T10:30:00Z',
  updatedBy: 'owner',
  version: 4,
  ...overrides,
});

export const articleSummaryOf = (article: Article): ArticleSummary => ({
  id: article.id,
  title: article.title,
  summary: article.summary,
  categoryId: article.categoryId,
  sourceTicketId: article.sourceTicketId,
  status: article.status,
  publishedAt: article.publishedAt,
  tagIds: article.tagIds,
  createdAt: article.createdAt,
  updatedAt: article.updatedAt,
  updatedBy: article.updatedBy,
  version: article.version,
});
