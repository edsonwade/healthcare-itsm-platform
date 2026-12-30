import { http as rest, HttpResponse } from 'msw';
import type {
  AnalysisChecklist,
  SearchHit,
  SearchHitTicket,
  SimilarTicket,
} from '@/features/search/types';
import { ARTICLE_ID } from './knowledgeHandlers';
import {
  CATEGORY_NETWORK,
  pageOf,
  SUBCATEGORY_VPN,
  TAG_URGENT,
  TICKET_ID,
  TICKET_ID_2,
} from './ticketHandlers';

/* Search fixtures for component tests, shaped like the backend responses (TASK-039, TASK-041). */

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

/** Similar tickets: a full one, and one that says as little as the backend allows. */
export const similarTicketsFixture = (): SimilarTicket[] => [
  {
    ticketId: TICKET_ID_2,
    easyVistaReference: 'EV-0907',
    subject: 'VPN tunnel drops at night',
    status: 'RESOLVED',
    priorityCode: 'P3',
    description: 'The tunnel closes after an hour.',
    errorMessage: 'ERR_TUNNEL_CLOSED (code 809)',
    match: {
      sharedWords: ['VPN', 'drops', 'ERR_TUNNEL_CLOSED'],
      sharedCategoryId: SUBCATEGORY_VPN,
      sharedTagIds: [TAG_URGENT],
    },
    resolution: {
      summary: 'New gateway profile.',
      rootCause: 'The rekey timer was too short.',
      solution: 'Import profile 7 on the gateway.',
      resolvedAt: '2026-11-03T10:00:00Z',
      calendarSeconds: 97_500,
      businessSeconds: 14_400,
      slaOutcome: 'RESOLVED_WITHIN_SLA',
    },
    articles: [{ id: ARTICLE_ID, title: 'Keep a VPN tunnel open', status: 'PUBLISHED' }],
  },
  {
    ticketId: '00000000-0000-4000-8000-0000000000b3',
    easyVistaReference: 'EV-0411',
    subject: 'VPN client missing',
    status: 'ARCHIVED',
    priorityCode: 'P5',
    description: null,
    errorMessage: null,
    match: { sharedWords: ['VPN'], sharedCategoryId: null, sharedTagIds: [] },
    resolution: {
      summary: 'Installed the client.',
      rootCause: null,
      solution: null,
      resolvedAt: '2026-05-20T10:00:00Z',
      calendarSeconds: 600,
      businessSeconds: null,
      slaOutcome: 'NOT_CONFIGURED',
    },
    articles: [],
  },
];

/** Default similar tickets: none, for tests that only pass through a ticket's overview. */
export const noSimilarTicketsHandler = () =>
  rest.get('*/api/v1/tickets/:id/similar', () => HttpResponse.json<SimilarTicket[]>([]));

/** Default analysis checklist: empty, for tests that only pass through a ticket's overview. */
export const emptyChecklistHandler = () =>
  rest.get('*/api/v1/tickets/:id/analysis-checklist', () =>
    HttpResponse.json<AnalysisChecklist>({ problemSummary: '', items: [] }),
  );

/** Default search: finds nothing, for tests that only pass through /search. */
export const emptySearchHandler = () =>
  rest.get('*/api/v1/search', () => HttpResponse.json(pageOf<SearchHit>([])));
