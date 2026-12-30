import type { PriorityCode, TicketStatus } from '@/components/common';

/*
 * Ticket API shapes (backend TicketController, TicketCommentController, TicketAttachmentController,
 * CategoryController and TagController under /api/v1). Instants are ISO-8601 strings.
 */

export type { PriorityCode, TicketStatus };

/** Backend `PageResponse`. */
export type PageResponse<T> = {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

/** One row of `GET /tickets` (backend `TicketSummaryResponse`). */
export type TicketSummary = {
  id: string;
  easyVistaReference: string;
  subject: string;
  priorityCode: PriorityCode;
  status: TicketStatus;
  categoryId: string | null;
  subcategoryId: string | null;
  receivedAt: string;
  updatedAt: string;
  favorite: boolean;
  version: number;
  requesterName?: string | null;
  source?: TicketSource | null;
};

/** The remaining EasyVista list columns, filled by import (backend `TicketSourceView`). */
export type TicketSource = {
  requesterEmail: string | null;
  entityName: string | null;
  supportTechnician: string | null;
  delayState: string | null;
  releaseNumber: string | null;
  additionalInfo: string | null;
};

/** `GET /tickets/{id}` (backend `TicketResponse`). */
export type Ticket = {
  id: string;
  easyVistaReference: string;
  subject: string;
  description: string | null;
  errorMessage: string | null;
  requesterName: string | null;
  categoryId: string | null;
  subcategoryId: string | null;
  priorityCode: PriorityCode;
  status: TicketStatus;
  /** Statuses the ticket can move to now. */
  allowedTargets: TicketStatus[];
  receivedAt: string;
  firstResponseAt: string | null;
  investigationAt: string | null;
  resolvedAt: string | null;
  archivedAt: string | null;
  statusBeforeArchive: TicketStatus | null;
  tagIds: string[];
  favorite: boolean;
  createdAt: string;
  createdBy: string;
  updatedAt: string;
  updatedBy: string;
  version: number;
  source?: TicketSource | null;
  affectedApplication: string | null;
  pastedText: string | null;
};

/** Body of `POST /tickets`; quick registration sends only the first four fields. */
export type RegisterTicketRequest = {
  easyVistaReference: string;
  subject: string;
  priorityCode: PriorityCode;
  receivedAt: string;
  description?: string;
  errorMessage?: string;
  requesterName?: string;
  categoryId?: string;
  subcategoryId?: string;
  tagIds?: string[];
  affectedApplication?: string;
  pastedText?: string;
};

/** Body of `PUT /tickets/{id}`: full replacement with the version last read. */
export type UpdateTicketRequest = Omit<RegisterTicketRequest, 'tagIds'> & {
  tagIds: string[];
  version: number;
};

/** Body of `POST /tickets/extract-text`. */
export type ExtractTextRequest = {
  text: string;
};

/** Response from `POST /tickets/extract-text`: proposed values, all nullable. */
export type ExtractTextResponse = {
  easyVistaReference: string | null;
  requesterName: string | null;
  affectedApplication: string | null;
  errorMessage: string | null;
  reportedSteps: string | null;
};

/** `GET /tickets/{id}/status-history` row; `previousStatus` is null for the registration. */
export type StatusHistoryEntry = {
  id: string;
  previousStatus: TicketStatus | null;
  newStatus: TicketStatus;
  changedAt: string;
  changedBy: string;
  reason: string | null;
  note: string | null;
};

export type TicketComment = {
  id: string;
  body: string;
  createdAt: string;
  createdBy: string;
  updatedAt: string;
  updatedBy: string;
  version: number;
};

/** Attachment metadata (backend `AttachmentResponse`). */
export type TicketAttachment = {
  id: string;
  ticketId: string;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  sha256Checksum: string;
  createdAt: string;
  createdBy: string;

  affectedApplication: string | null;
  screenLabel: string | null;
  extractedText: string | null;
};

/** Body of `PATCH /tickets/{id}/attachments/{attachmentId}` (TASK-056). */
export type UpdateAttachmentMetadataRequest = {
  affectedApplication: string | null;
  screenLabel: string | null;
  extractedText: string | null;

};

/** `GET /categories`: top-level categories with their subcategories. */
export type Category = {
  id: string;
  parentId: string | null;
  name: string;
  description: string | null;
  active: boolean;
  sortOrder: number;
  version: number;
  subcategories: Category[];
};

export type Tag = {
  id: string;
  name: string;
  colorToken: string | null;
  version: number;
};

/** Sort properties the backend list accepts (TicketController.SORTABLE). */
export type TicketSortField =
  'receivedAt' | 'updatedAt' | 'priorityCode' | 'status' | 'subject' | 'easyvistaReference';
export type SortDirection = 'asc' | 'desc';

/** List filters as kept in the URL search params. `page` is 1-based (the API is 0-based). */
export type TicketListFilters = {
  q: string;
  statuses: TicketStatus[];
  priorities: PriorityCode[];
  categoryId: string | null;
  includeArchived: boolean;
  favorites: boolean;
  sort: TicketSortField;
  direction: SortDirection;
  page: number;
};
