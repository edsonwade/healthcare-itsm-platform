import { http as rest, HttpResponse } from 'msw';
import type { ImportJob, ImportRow } from '@/features/importexport/types';
import { pageOf } from './ticketHandlers';

/* Import fixtures shaped like the backend responses (TASK-045). All names are invented. */

const apiUrl = (path: string) => `*/api/v1${path}`;

export const IMPORT_ID = '00000000-0000-4000-8000-0000000000d9';

export const importJobFixture = (overrides: Partial<ImportJob> = {}): ImportJob => ({
  id: IMPORT_ID,
  fileName: 'lista.csv',
  fileType: 'CSV',
  fileSizeBytes: 2048,
  status: 'PREVIEWED',
  duplicateStrategy: null,
  totalRows: 7,
  validRows: 6,
  errorRows: 1,
  newTickets: 3,
  reopenedTickets: 1,
  changedTickets: 1,
  unchangedTickets: 1,
  importedRows: 0,
  skippedRows: 0,
  failedRows: 0,
  unknownStatuses: [],
  createdAt: '2026-12-15T10:00:00Z',
  confirmedAt: null,
  completedAt: null,
  ...overrides,
});

export const importRowFixture = (overrides: Partial<ImportRow> = {}): ImportRow => ({
  line: 2,
  easyVistaReference: 'I-1',
  subject: 'VPN',
  status: 'VALID',
  kind: 'NEW',
  changedFields: [],
  messages: [],
  ticketId: null,
  ...overrides,
});

/** `GET /imports/{id}`: whatever `job` returns at the time of the request. */
export const importJobHandler = (job: () => ImportJob) =>
  rest.get(apiUrl('/imports/:id'), () => HttpResponse.json(job()));

/** `GET /imports/{id}/rows`; records the query strings. */
export const importRowsHandler = (rows: ImportRow[], seen: string[] = [], total = rows.length) =>
  rest.get(apiUrl('/imports/:id/rows'), ({ request }) => {
    const url = new URL(request.url);
    seen.push(url.search);
    return HttpResponse.json(pageOf(rows, Number(url.searchParams.get('page')), 50, total));
  });
