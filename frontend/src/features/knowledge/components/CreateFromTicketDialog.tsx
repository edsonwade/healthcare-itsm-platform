import { Button } from '@/components/ui/button';
import { FormAlert } from '@/features/tickets/components/fields';
import { useStartArticle } from '../useStartArticle';
import { ModalDialog } from './ModalDialog';
import { TicketSearch } from './TicketSearch';

/** Picks a resolved ticket; the server fills in a draft from it, which opens in the editor. */
export function CreateFromTicketDialog({ onCancel }: { onCancel: () => void }) {
  const { start, error, pending } = useStartArticle();

  return (
    <ModalDialog
      title="Create from a ticket"
      description="Choose a resolved ticket. Its problem, root cause and solution fill in a draft that you review before publishing."
      pending={pending}
      onCancel={onCancel}
    >
      {error !== null ? <FormAlert>{error}</FormAlert> : null}
      <TicketSearch
        resolvedOnly
        actionLabel="Use"
        isDisabled={() => pending}
        onPick={(ticket) => void start(ticket.id)}
      />
      <div className="flex justify-end">
        <Button variant="ghost" disabled={pending} onClick={onCancel}>
          Cancel
        </Button>
      </div>
    </ModalDialog>
  );
}
