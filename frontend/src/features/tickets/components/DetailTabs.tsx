
import { ArrowRight, FileText, History, Image, MessageSquare, Paperclip } from 'lucide-react';

import { ArrowRight, FileText, History, MessageSquare, Paperclip } from 'lucide-react';

import { useState, type FormEvent, type ReactNode } from 'react';
import { EmptyState, ErrorState, LoadingSkeleton, StatusBadge } from '@/components/common';
import { Button } from '@/components/ui/button';
import { isApiError } from '@/lib/api/apiError';
import { tr, useT } from '@/lib/i18n';
import {
  useAddComment,
  useAttachments,
  useCanWrite,
  useComments,
  useStatusHistory,
  useUploadAttachment,
} from '../api';
import { EASYVISTA_FIELDS } from '../easyVista';
import { formatDateTime, formatFileSize } from '../format';
import type { Tag, Ticket } from '../types';
import { AttachmentUpload } from './AttachmentUpload';
import { TextAreaField } from './fields';
import { MarkdownPreview } from './MarkdownPreview';

import { isPhotoAttachment } from '../photoUtils';
import { PhotoViewer } from './PhotoViewer';


/*
 * Detail tab panels (FRONTEND_ARCHITECTURE.md: overview, status history, comments, attachments).
 * The investigations and resolutions tabs live in features/investigations (TASK-032) and
 * features/resolutions (TASK-034); the SLA tab arrives with its own module.
 * Each panel has its own loading, empty and error state.
 */

const errorText = (error: unknown, fallback: string) =>
  isApiError(error) ? (error.detail ?? error.title) : fallback;

function Term({ label, children }: { label: string; children: ReactNode }) {
  const t = useT();
  return (
    <div className="flex flex-col gap-0.5">
      <dt className="text-xs font-medium text-muted-foreground">{t(label)}</dt>
      <dd className="text-sm text-foreground">{children}</dd>
    </div>
  );
}

const none = <span className="text-muted-foreground">—</span>;

function When({ iso, timeZone }: { iso: string | null; timeZone: string }) {
  return iso === null ? none : <time dateTime={iso}>{formatDateTime(iso, timeZone)}</time>;
}

type OverviewProps = {
  ticket: Ticket;
  timeZone: string;
  categoryName: string | undefined;
  tags: readonly Tag[] | undefined;
};

export function OverviewTab({ ticket, timeZone, categoryName, tags }: OverviewProps) {
  const tagNames = ticket.tagIds.map((id) => tags?.find((tag) => tag.id === id)?.name ?? id);
  return (
    <div className="flex flex-col gap-6">
      <dl className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <Term label="Requester">{ticket.requesterName ?? none}</Term>
        <Term label="Category">{categoryName ?? none}</Term>
        <Term label="Tags">{tagNames.length > 0 ? tagNames.join(', ') : none}</Term>
        <Term label="Received">
          <When iso={ticket.receivedAt} timeZone={timeZone} />
        </Term>
        <Term label="First response">
          <When iso={ticket.firstResponseAt} timeZone={timeZone} />
        </Term>
        <Term label="Investigation started">
          <When iso={ticket.investigationAt} timeZone={timeZone} />
        </Term>
        <Term label="Resolved">
          <When iso={ticket.resolvedAt} timeZone={timeZone} />
        </Term>
        <Term label="Created">
          <When iso={ticket.createdAt} timeZone={timeZone} /> {tr('by')} {ticket.createdBy}
        </Term>
        <Term label="Last updated">
          <When iso={ticket.updatedAt} timeZone={timeZone} /> {tr('by')} {ticket.updatedBy}
        </Term>
      </dl>
      {ticket.source ? (
        <section aria-labelledby="ticket-easyvista" className="flex flex-col gap-1.5">
          <h2 id="ticket-easyvista" className="text-sm font-medium text-foreground">
            EasyVista
          </h2>
          <dl className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {EASYVISTA_FIELDS.map(({ label, value }) => (
              <Term key={label} label={label}>
                {value(ticket) ?? none}
              </Term>
            ))}
          </dl>
        </section>
      ) : null}
      <section aria-labelledby="ticket-description" className="flex flex-col gap-1.5">
        <h2 id="ticket-description" className="text-sm font-medium text-foreground">
          {tr('Description')}
        </h2>
        {ticket.description !== null ? (
          <MarkdownPreview source={ticket.description} />
        ) : (
          <p className="text-sm text-muted-foreground">{tr('No description.')}</p>
        )}
      </section>
      <section aria-labelledby="ticket-error-message" className="flex flex-col gap-1.5">
        <h2 id="ticket-error-message" className="text-sm font-medium text-foreground">
          {tr('Error message')}
        </h2>
        {ticket.errorMessage !== null ? (
          <pre className="max-h-80 overflow-auto whitespace-pre-wrap rounded-xl border bg-muted/50 p-3 font-mono text-xs text-foreground">
            {ticket.errorMessage}
          </pre>
        ) : (
          <p className="text-sm text-muted-foreground">{tr('No error message.')}</p>
        )}
      </section>
    </div>
  );
}

export function StatusHistoryTab({ ticketId, timeZone }: { ticketId: string; timeZone: string }) {
  const history = useStatusHistory(ticketId);
  if (history.isPending) return <LoadingSkeleton rows={4} label="Loading status history…" />;
  if (history.isError) {
    return (
      <ErrorState
        title="Could not load the status history"
        description={errorText(history.error, 'Try again.')}
        onRetry={() => void history.refetch()}
      />
    );
  }
  if (history.data.length === 0) {
    return <EmptyState icon={History} title="No status changes yet" />;
  }
  return (
    <ol className="flex flex-col gap-3" aria-label={tr('Status history')}>
      {history.data.map((entry) => (
        <li key={entry.id} className="glass-panel flex flex-col gap-1.5 p-3">
          <div className="flex flex-wrap items-center gap-2">
            {entry.previousStatus !== null ? (
              <>
                <StatusBadge status={entry.previousStatus} />
                <ArrowRight aria-label={tr('to')} className="size-4 text-muted-foreground" />
              </>
            ) : (
              <span className="text-xs text-muted-foreground">{tr('Registered as')}</span>
            )}
            <StatusBadge status={entry.newStatus} />
          </div>
          <p className="text-xs text-muted-foreground">
            <When iso={entry.changedAt} timeZone={timeZone} /> {tr('by')} {entry.changedBy}
          </p>
          {entry.reason !== null ? (
            <p className="text-sm">
              <span className="font-medium">{tr('Reason:')}</span> {entry.reason}
            </p>
          ) : null}
          {entry.note !== null ? <MarkdownPreview source={entry.note} /> : null}
        </li>
      ))}
    </ol>
  );
}

export function CommentsTab({
  ticketId,
  timeZone,
  archived,
}: {
  ticketId: string;
  timeZone: string;
  archived: boolean;
}) {
  const comments = useComments(ticketId);
  const add = useAddComment(ticketId);
  const canWrite = useCanWrite();
  const [body, setBody] = useState('');
  const [error, setError] = useState<string | null>(null);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (body.trim() === '') {
      setError(tr('Write a comment first.'));
      return;
    }
    setError(null);
    try {
      await add.mutateAsync(body);
      setBody('');
    } catch (failure) {
      const fieldMessage = isApiError(failure)
        ? failure.errors.find((violation) => violation.field === 'body')?.message
        : undefined;
      setError(fieldMessage ?? errorText(failure, 'The comment could not be saved. Try again.'));
    }
  };

  return (
    <div className="flex flex-col gap-4">
      {comments.isPending ? (
        <LoadingSkeleton rows={3} label="Loading comments…" />
      ) : comments.isError ? (
        <ErrorState
          title="Could not load the comments"
          description={errorText(comments.error, 'Try again.')}
          onRetry={() => void comments.refetch()}
        />
      ) : comments.data.length === 0 ? (
        <EmptyState
          icon={MessageSquare}
          title="No comments yet"
          {...(canWrite && !archived ? { description: 'Add the first note below.' } : {})}
        />
      ) : (
        <ul className="flex flex-col gap-3" aria-label={tr('Comments')}>
          {comments.data.map((comment) => (
            <li key={comment.id} className="glass-panel flex flex-col gap-1 p-3">
              <p className="text-xs text-muted-foreground">
                {comment.createdBy} · <When iso={comment.createdAt} timeZone={timeZone} />
                {comment.updatedAt !== comment.createdAt ? ` ${tr('(edited)')}` : ''}
              </p>
              <MarkdownPreview source={comment.body} />
            </li>
          ))}
        </ul>
      )}

      {canWrite && !archived ? (
        <form
          noValidate
          onSubmit={(event) => void submit(event)}
          className="flex flex-col gap-2"
          aria-label={tr('Add comment')}
        >
          <TextAreaField
            label="New comment"
            value={body}
            maxLength={10_000}
            error={error ?? undefined}
            onChange={(event) => setBody(event.target.value)}
          />
          <div>
            <Button type="submit" size="sm" variant="secondary" disabled={add.isPending}>
              {add.isPending ? 'Adding…' : 'Add comment'}
            </Button>
          </div>
        </form>
      ) : null}
    </div>
  );
}

export function AttachmentsTab({ ticketId, timeZone }: { ticketId: string; timeZone: string }) {
  const attachments = useAttachments(ticketId);
  const upload = useUploadAttachment(ticketId);
  const canWrite = useCanWrite();

  const [viewingId, setViewingId] = useState<string | null>(null);

  const viewingAttachment = attachments.data?.find((a) => a.id === viewingId) ?? null;


  return (
    <div className="flex flex-col gap-4">
      {canWrite ? (
        <AttachmentUpload
          onUpload={async (file) => {
            await upload.mutateAsync(file);
          }}
        />
      ) : null}
      {attachments.isPending ? (
        <LoadingSkeleton rows={3} label="Loading attachments…" />
      ) : attachments.isError ? (
        <ErrorState
          title="Could not load the attachments"
          description={errorText(attachments.error, 'Try again.')}
          onRetry={() => void attachments.refetch()}
        />
      ) : attachments.data.length === 0 ? (
        <EmptyState icon={Paperclip} title="No attachments" />
      ) : (
        <ul className="flex flex-col gap-2" aria-label={tr('Attachments')}>
          {attachments.data.map((file) => (
            <li key={file.id} className="glass-panel flex flex-wrap items-center gap-3 p-3">

              {isPhotoAttachment(file) ? (
                <Image aria-hidden="true" className="size-4 text-muted-foreground" />
              ) : (
                <FileText aria-hidden="true" className="size-4 text-muted-foreground" />
              )}
              {isPhotoAttachment(file) ? (
                <button
                  type="button"
                  onClick={() => setViewingId(file.id === viewingId ? null : file.id)}
                  className="font-mono text-sm text-accent-foreground underline hover:no-underline"
                >
                  {file.fileName}
                </button>
              ) : (
                <span className="font-mono text-sm text-foreground">{file.fileName}</span>
              )}

              <FileText aria-hidden="true" className="size-4 text-muted-foreground" />
              <span className="font-mono text-sm text-foreground">{file.fileName}</span>

              <span className="text-xs text-muted-foreground">
                {formatFileSize(file.sizeBytes)} · {file.createdBy} ·{' '}
                <When iso={file.createdAt} timeZone={timeZone} />
              </span>

              {isPhotoAttachment(file) && file.affectedApplication ? (
                <span className="text-xs text-muted-foreground">
                  · {file.affectedApplication}
                  {file.screenLabel ? ` / ${file.screenLabel}` : ''}
                </span>
              ) : null}

            </li>
          ))}
        </ul>
      )}

      {viewingAttachment !== null ? (
        <PhotoViewer
          ticketId={ticketId}
          attachment={viewingAttachment}
          imageUrl={`/api/v1/tickets/${encodeURIComponent(ticketId)}/attachments/${encodeURIComponent(viewingAttachment.id)}/content`}
          canWrite={canWrite}
          onClose={() => setViewingId(null)}
        />
      ) : null}

    </div>
  );
}
