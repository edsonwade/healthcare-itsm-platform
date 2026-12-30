import { http as rest, HttpResponse } from 'msw';
import type {
  Category,
  PageResponse,
  StatusHistoryEntry,
  Tag,
  Ticket,
  TicketAttachment,
  TicketComment,
  TicketSummary,
} from '@/features/tickets/types';

/*
 * Ticket and catalog fixtures for component tests, shaped like the backend responses (TASK-019,
 * TASK-021, TASK-022). `ticketHandlers()` is part of the default test server so screens that
 * only pass through /tickets need no setup; tests override single endpoints with `server.use`.
 */

// Origin wildcard: built when the module loads, also in node-environment test files.
const apiUrl = (path: string) => `*/api/v1${path}`;

export const CATEGORY_NETWORK = '00000000-0000-4000-8000-0000000000c1';
export const SUBCATEGORY_VPN = '00000000-0000-4000-8000-0000000000c2';
export const CATEGORY_HARDWARE = '00000000-0000-4000-8000-0000000000c3';
export const TAG_URGENT = '00000000-0000-4000-8000-0000000000e1';
export const TAG_VIP = '00000000-0000-4000-8000-0000000000e2';
export const TICKET_ID = '00000000-0000-4000-8000-0000000000b1';
export const TICKET_ID_2 = '00000000-0000-4000-8000-0000000000b2';

export const categoriesFixture = (): Category[] => [
  {
    id: CATEGORY_NETWORK,
    parentId: null,
    name: 'Network',
    description: null,
    active: true,
    sortOrder: 1,
    version: 0,
    subcategories: [
      {
        id: SUBCATEGORY_VPN,
        parentId: CATEGORY_NETWORK,
        name: 'VPN',
        description: null,
        active: true,
        sortOrder: 1,
        version: 0,
        subcategories: [],
      },
    ],
  },
  {
    id: CATEGORY_HARDWARE,
    parentId: null,
    name: 'Hardware',
    description: null,
    active: true,
    sortOrder: 2,
    version: 0,
    subcategories: [],
  },
];

export const tagsFixture = (): Tag[] => [
  { id: TAG_URGENT, name: 'urgent', colorToken: null, version: 0 },
  { id: TAG_VIP, name: 'vip', colorToken: null, version: 0 },
];

export const ticketFixture = (overrides: Partial<Ticket> = {}): Ticket => ({
  id: TICKET_ID,
  easyVistaReference: 'EV-1001',
  subject: 'VPN drops every hour',
  description: 'The VPN client disconnects.',
  errorMessage: 'ERR_TUNNEL_CLOSED',
  requesterName: 'Ana Costa',
  categoryId: CATEGORY_NETWORK,
  subcategoryId: SUBCATEGORY_VPN,
  priorityCode: 'P2',
  status: 'IN_PROGRESS',
  allowedTargets: ['WAITING', 'RESOLVED'],
  receivedAt: '2026-12-15T09:30:00Z',
  firstResponseAt: '2026-12-15T09:45:00Z',
  investigationAt: '2026-12-15T10:00:00Z',
  resolvedAt: null,
  archivedAt: null,
  statusBeforeArchive: null,
  tagIds: [TAG_URGENT],
  favorite: false,
  createdAt: '2026-12-15T09:31:00Z',
  createdBy: 'owner',
  updatedAt: '2026-12-15T10:00:00Z',
  updatedBy: 'owner',
  version: 3,
  affectedApplication: null,
  pastedText: null,
  ...overrides,
});

export const summaryOf = (ticket: Ticket): TicketSummary => ({
  id: ticket.id,
  easyVistaReference: ticket.easyVistaReference,
  subject: ticket.subject,
  priorityCode: ticket.priorityCode,
  status: ticket.status,
  categoryId: ticket.categoryId,
  subcategoryId: ticket.subcategoryId,
  receivedAt: ticket.receivedAt,
  updatedAt: ticket.updatedAt,
  favorite: ticket.favorite,
  version: ticket.version,
});

export const pageOf = <T>(
  content: T[],
  page = 0,
  size = 20,
  total = content.length,
): PageResponse<T> => ({
  content,
  page,
  size,
  totalElements: total,
  totalPages: Math.ceil(total / size),
});

export const ticketsPageFixture = (): PageResponse<TicketSummary> =>
  pageOf([
    summaryOf(ticketFixture()),
    summaryOf(
      ticketFixture({
        id: TICKET_ID_2,
        easyVistaReference: 'EV-1002',
        subject: 'Printer offline',
        priorityCode: 'P4',
        status: 'NEW',
        categoryId: CATEGORY_HARDWARE,
        subcategoryId: null,
        favorite: true,
      }),
    ),
  ]);

export const historyFixture = (): StatusHistoryEntry[] => [
  {
    id: '00000000-0000-4000-8000-0000000000f1',
    previousStatus: null,
    newStatus: 'NEW',
    changedAt: '2026-12-15T09:31:00Z',
    changedBy: 'owner',
    reason: null,
    note: null,
  },
  {
    id: '00000000-0000-4000-8000-0000000000f2',
    previousStatus: 'NEW',
    newStatus: 'IN_PROGRESS',
    changedAt: '2026-12-15T10:00:00Z',
    changedBy: 'owner',
    reason: null,
    note: 'Started the investigation.',
  },
];

export const commentsFixture = (): TicketComment[] => [
  {
    id: '00000000-0000-4000-8000-0000000000d1',
    body: 'Asked the user for the client logs.',
    createdAt: '2026-12-15T10:05:00Z',
    createdBy: 'owner',
    updatedAt: '2026-12-15T10:05:00Z',
    updatedBy: 'owner',
    version: 0,
  },
];


export const ATTACHMENT_ID = '00000000-0000-4000-8000-0000000000a9';
export const PHOTO_ATTACHMENT_ID = '00000000-0000-4000-8000-0000000000aa';

export const attachmentsFixture = (): TicketAttachment[] => [
  {
    id: ATTACHMENT_ID,

export const attachmentsFixture = (): TicketAttachment[] => [
  {
    id: '00000000-0000-4000-8000-0000000000a9',

    ticketId: TICKET_ID,
    fileName: 'vpn-client.log',
    contentType: 'text/plain',
    sizeBytes: 2048,
    sha256Checksum: 'a'.repeat(64),
    createdAt: '2026-12-15T10:06:00Z',
    createdBy: 'owner',

    affectedApplication: null,
    screenLabel: null,
    extractedText: null,
  },
  {
    id: PHOTO_ATTACHMENT_ID,
    ticketId: TICKET_ID,
    fileName: 'error-screenshot.png',
    contentType: 'image/png',
    sizeBytes: 150_000,
    sha256Checksum: 'b'.repeat(64),
    createdAt: '2026-12-15T10:07:00Z',
    createdBy: 'owner',
    affectedApplication: null,
    screenLabel: null,
    extractedText: null,

  },
];

export const problem = (
  status: number,
  detail: string,
  errors?: { field: string; message: string }[],
) =>
  HttpResponse.json(
    { title: 'Request failed', status, detail, ...(errors !== undefined ? { errors } : {}) },
    { status, headers: { 'Content-Type': 'application/problem+json' } },
  );

/** Default ticket API: a two-ticket list, the catalog, and one ticket with its tabs. */
export function ticketHandlers() {
  return [
    rest.get(apiUrl('/tickets'), () => HttpResponse.json(ticketsPageFixture())),
    rest.get(apiUrl('/categories'), () => HttpResponse.json(categoriesFixture())),
    rest.get(apiUrl('/tags'), () => HttpResponse.json(tagsFixture())),
    rest.get(apiUrl('/tickets/:id'), ({ params }) =>
      params.id === TICKET_ID
        ? HttpResponse.json(ticketFixture())
        : problem(404, 'Ticket not found.'),
    ),
    rest.get(apiUrl('/tickets/:id/status-history'), () => HttpResponse.json(historyFixture())),
    rest.get(apiUrl('/tickets/:id/comments'), () => HttpResponse.json(commentsFixture())),
    rest.get(apiUrl('/tickets/:id/attachments'), () => HttpResponse.json(attachmentsFixture())),

    rest.post(apiUrl('/tickets/:id/attachments/:attachmentId/extract-text'), () =>
      HttpResponse.json({ extractedText: 'Error: Connection timeout at 10:05:23' }),
    ),
    rest.patch(apiUrl('/tickets/:id/attachments/:attachmentId'), async ({ request, params }) => {
      const body = (await request.json()) as Record<string, unknown>;
      const attachment = attachmentsFixture().find((a) => a.id === params.attachmentId);
      if (!attachment) {
        return problem(404, 'Attachment not found.');
      }
      return HttpResponse.json({
        ...attachment,
        affectedApplication: body.affectedApplication ?? null,
        screenLabel: body.screenLabel ?? null,
        extractedText: body.extractedText ?? null,
      });
    }),

    rest.post(apiUrl('/tickets/extract-text'), () =>
      HttpResponse.json({
        easyVistaReference: null,
        requesterName: null,
        affectedApplication: null,
        errorMessage: null,
        reportedSteps: null,
      }),
    ),
    rest.get(apiUrl('/tickets/:id/analysis-checklist'), () =>
      HttpResponse.json({
        problemSummary: 'VPN drops (Cisco AnyConnect). Error: Connection timeout.',
        items: [
          {
            text: 'Investigate the reported error: Connection timeout.',
            sourceType: 'SELF',
            sourceId: null,
            sourceLabel: 'EV-20230001',
          },
          {
            text: 'Check Cisco AnyConnect system status and recent changes.',
            sourceType: 'SELF',
            sourceId: null,
            sourceLabel: 'EV-20230001',
          },
        ],
      }),
    ),
  ];
}
