import type { TicketStatus } from '@/components/common';
import { TICKET_STATUSES } from '@/features/tickets/schemas';
import type { DuplicateStrategy, ExportRequest, ImportJob, ImportRow } from './types';

/** Limits of the backend (`app.import.*`); the server checks them again. */
export const MAX_FILE_BYTES = 10 * 1024 * 1024;
export const ACCEPTED_FILES = '.csv,.xlsx,.json';

/** Why a file cannot be sent, or null when it can. */
export function fileProblem(file: File): string | null {
  if (!/\.(csv|xlsx|json)$/i.test(file.name)) {
    return 'Choose a CSV, Excel (.xlsx) or JSON file.';
  }
  if (file.size === 0) return 'The file is empty.';
  if (file.size > MAX_FILE_BYTES) return 'The file is larger than 10 MB.';
  return null;
}

/** ARCHIVED is this application's own: no file status can stand for it. */
export const MAPPABLE_STATUSES: readonly TicketStatus[] = TICKET_STATUSES.filter(
  (status) => status !== 'ARCHIVED',
);

export const isImporting = (job: ImportJob): boolean =>
  job.status === 'CONFIRMED' || job.status === 'IMPORTING';

/** Tickets in the file that exist here and differ: only then the choice matters. */
export const existingToChange = (job: ImportJob): number =>
  job.reopenedTickets + job.changedTickets;

export const ticketsToWrite = (job: ImportJob, strategy: DuplicateStrategy | null): number =>
  job.newTickets + (strategy === 'UPDATE' ? existingToChange(job) : 0);

const FIELD_LABELS: Record<string, string> = {
  subject: 'subject',
  priorityCode: 'priority',
  receivedAt: 'creation date',
  requesterName: 'requester',
  category: 'category',
  requesterEmail: 'requester email',
  entityName: 'entity',
  supportTechnician: 'support technician',
  delayState: 'delay state',
  releaseNumber: 'release number',
  additionalInfo: 'additional information',
  status: 'status',
};

export const changesText = (row: ImportRow): string | null =>
  row.changedFields.length === 0
    ? null
    : `Changes: ${row.changedFields.map((field) => FIELD_LABELS[field] ?? field).join(', ')}.`;

export const KIND_LABELS = {
  NEW: 'New',
  REOPENED: 'Reopened',
  CHANGED: 'Changed',
  UNCHANGED: 'Unchanged',
} as const;

export const OUTCOME_LABELS = {
  VALID: 'Not imported',
  INVALID: 'Error',
  IMPORTED: 'Imported',
  SKIPPED: 'Skipped',
  FAILED: 'Failed',
} as const;

export type RowFilter = { value: string; label: string };

/** `value` is the query string of the rows endpoint. */
export const PREVIEW_FILTERS: readonly RowFilter[] = [
  { value: '', label: 'All rows' },
  { value: 'status=INVALID', label: 'Errors' },
  { value: 'kind=NEW', label: 'New' },
  { value: 'kind=REOPENED', label: 'Reopened' },
  { value: 'kind=CHANGED', label: 'Changed' },
  { value: 'kind=UNCHANGED', label: 'Unchanged' },
];

export const RESULT_FILTERS: readonly RowFilter[] = [
  { value: '', label: 'All rows' },
  { value: 'status=IMPORTED', label: 'Imported' },
  { value: 'status=SKIPPED', label: 'Skipped' },
  { value: 'status=FAILED', label: 'Failed' },
  { value: 'status=INVALID', label: 'Errors' },
];

export function exportParams(request: ExportRequest, timeZone: string): URLSearchParams {
  const params = new URLSearchParams({ format: request.format, timeZone });
  if (request.q.trim() !== '') params.set('q', request.q.trim());
  request.statuses.forEach((status) => params.append('status', status));
  request.priorities.forEach((priority) => params.append('priority', priority));
  if (request.categoryId !== null) params.set('categoryId', request.categoryId);
  if (request.includeArchived) params.set('includeArchived', 'true');
  return params;
}
