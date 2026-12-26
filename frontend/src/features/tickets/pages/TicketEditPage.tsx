import { useNavigate, useParams } from 'react-router';
import { ErrorState, LoadingSkeleton, PageHeader } from '@/components/common';
import { isApiError } from '@/lib/api/apiError';
import {
  useCanWrite,
  useCategories,
  useTags,
  useTicket,
  useUpdateTicket,
  useUploadAttachment,
  useUserTimeZone,
} from '../api';
import { TicketForm } from '../components/TicketForm';
import { ticketToFormValues, toUpdateRequest } from '../schemas';

/** Edits a ticket: full replacement with the version last read (409 when it changed meanwhile). */
export function TicketEditPage() {
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const timeZone = useUserTimeZone();
  const canWrite = useCanWrite();
  const ticket = useTicket(id);
  const update = useUpdateTicket(id);
  const uploadAttachment = useUploadAttachment(id);
  const categories = useCategories();
  const tags = useTags();

  if (ticket.isPending) {
    return <LoadingSkeleton rows={6} label="Loading ticket…" className="glass-panel mt-3 p-5" />;
  }
  if (ticket.isError) {
    const notFound = isApiError(ticket.error) && ticket.error.status === 404;
    return (
      <ErrorState
        className="mt-3"
        title={notFound ? 'Ticket not found' : 'Could not load the ticket'}
        description={
          isApiError(ticket.error) ? (ticket.error.detail ?? ticket.error.title) : 'Try again.'
        }
        {...(notFound ? {} : { onRetry: () => void ticket.refetch() })}
      />
    );
  }

  const current = ticket.data;
  const archived = current.status === 'ARCHIVED';

  return (
    <div className="flex max-w-3xl flex-col gap-6 pt-3">
      <PageHeader title={`Edit ${current.easyVistaReference}`} description={current.subject} />
      {!canWrite || archived ? (
        <p role="alert" className="text-sm text-muted-foreground">
          {archived
            ? 'Archived tickets cannot be edited. Restore it first.'
            : 'Your role is read-only: you cannot edit tickets.'}
        </p>
      ) : (
        <div className="glass-panel p-5">
          <TicketForm
            // A reload brings a new version: start the form again from it.
            key={current.version}
            mode="update"
            variant="full"
            defaultValues={ticketToFormValues(current, timeZone)}
            timeZone={timeZone}
            categories={categories.data}
            tags={tags.data}
            submitLabel="Save changes"
            onCancel={() => void navigate(`/tickets/${current.id}`)}
            onReload={() => void ticket.refetch()}
            onImagePaste={(file) => void uploadAttachment.mutateAsync(file)}
            submit={async (values) => {
              await update.mutateAsync(toUpdateRequest(values, timeZone, current.version));
              await navigate(`/tickets/${current.id}`);
            }}
          />
        </div>
      )}
    </div>
  );
}
