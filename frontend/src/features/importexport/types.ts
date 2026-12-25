import type { PriorityCode, TicketStatus } from '@/components/common';

/* Import and export API shapes (backend ImportController and ExportController). */

export type ImportJobStatus =
  'PREVIEWED' | 'CONFIRMED' | 'IMPORTING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';

export type ImportChangeKind = 'NEW' | 'REOPENED' | 'CHANGED' | 'UNCHANGED';

export type ImportRowStatus = 'VALID' | 'INVALID' | 'IMPORTED' | 'SKIPPED' | 'FAILED';

/** What to do with tickets that already exist. */
export type DuplicateStrategy = 'SKIP' | 'UPDATE';

/** Backend `ImportJobView`. */
export type ImportJob = {
  id: string;
  fileName: string;
  fileType: 'CSV' | 'XLSX' | 'JSON';
  fileSizeBytes: number;
  status: ImportJobStatus;
  duplicateStrategy: DuplicateStrategy | null;
  totalRows: number;
  validRows: number;
  errorRows: number;
  newTickets: number;
  reopenedTickets: number;
  changedTickets: number;
  unchangedTickets: number;
  importedRows: number;
  skippedRows: number;
  failedRows: number;
  /** Statuses of the file nobody said the meaning of yet. */
  unknownStatuses: string[];
  createdAt: string;
  confirmedAt: string | null;
  completedAt: string | null;
};

/** Backend `ImportRowView`. */
export type ImportRow = {
  line: number;
  easyVistaReference: string | null;
  subject: string | null;
  status: ImportRowStatus;
  kind: ImportChangeKind | null;
  changedFields: string[];
  messages: string[];
  ticketId: string | null;
};

export type StatusMapping = { fileStatus: string; status: TicketStatus };

export type ExportFormat = 'xlsx' | 'csv';

export type ExportRequest = {
  format: ExportFormat;
  q: string;
  statuses: TicketStatus[];
  priorities: PriorityCode[];
  categoryId: string | null;
  includeArchived: boolean;
};
