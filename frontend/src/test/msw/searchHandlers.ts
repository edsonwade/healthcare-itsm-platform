import { http as rest, HttpResponse } from 'msw';
import type { SearchHit, SearchHitTicket } from '@/features/search/types';
import { ARTICLE_ID } from './knowledgeHandlers';
import { CATEGORY_NETWORK, pageOf, SUBCATEGORY_VPN, TICKET_ID } from './ticketHandlers';

/* Search fixtures for component tests, shaped like the backend responses (TASK-039). */

const ticket: SearchHitTicket = {
  id: TICKET_ID,
  easyVistaReference: 'EV-1001',
  subject: 'VPN drops every hour',
  status: 'RESOLVED',
  priorityCode: 'P2',
};

/** One match of each source, for a search such as `vpn`. */
export const searchHitsFixture = (): SearchHit[] => [
  {
    source: 'TICKET',
    id: TICKET_ID,
    title: 'VPN drops every hour',
    excerpt: 'The VPN client disconnects.',
    occurredAt: '2026-12-15T09:30:00Z',
    categoryId: SUBCATEGORY_VPN,
    ticket,
    articleStatus: null,
  },
  {
    source: 'INVESTIGATION',
    id: '00000000-0000-4000-8000-000000000091',
    title: 'Compare the timers',
    excerpt: '…the rekey timer of the vpn gateway is shorter…',
    occurredAt: '2026-12-15T10:00:00Z',
    categoryId: SUBCATEGORY_VPN,
    ticket,
    articleStatus: null,
  },
  {
    source: 'RESOLUTION',
    id: '00000000-0000-4000-8000-000000000092',
    title: 'VPN drops every hour',
    excerpt: 'New gateway profile.',
    occurredAt: '2026-12-16T08:00:00Z',
    categoryId: SUBCATEGORY_VPN,
    ticket,
    articleStatus: null,
  },
  {
    source: 'ARTICLE',
    id: ARTICLE_ID,
    title: 'Keep a VPN tunnel open',
    excerpt: null,
    occurredAt: '2026-12-16T09:00:00Z',
    categoryId: CATEGORY_NETWORK,
    ticket: null,
    articleStatus: 'PUBLISHED',
  },
];

/** Default search: finds nothing, for tests that only pass through /search. */
export const emptySearchHandler = () =>
  rest.get('*/api/v1/search', () => HttpResponse.json(pageOf<SearchHit>([])));
