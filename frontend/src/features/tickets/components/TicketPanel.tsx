import { X } from 'lucide-react';
import { useEffect, useRef, type ReactNode } from 'react';
import { Link } from 'react-router';
import { PriorityBadge, StatusBadge } from '@/components/common';
import { Button } from '@/components/ui/button';
import { useT } from '@/lib/i18n';
import { EASYVISTA_FIELDS } from '../easyVista';
import type { TicketSummary } from '../types';
import { primaryLinkClass } from './linkStyles';

type TicketPanelProps = {
  ticket: TicketSummary;
  category: string | undefined;
  received: string;
  onClose: () => void;
};

function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="break-words font-medium">{children}</dd>
    </div>
  );
}

/** Everything about one row of the list, beside it, so the table can stay short. */
export function TicketPanel({ ticket, category, received, onClose }: TicketPanelProps) {
  const t = useT();
  const heading = useRef<HTMLHeadingElement>(null);
  // Focus follows the choice, so keyboard and screen reader users land on the details.
  useEffect(() => heading.current?.focus(), [ticket.id]);

  return (
    <section
      aria-labelledby="ticket-panel-title"
      className="glass-panel flex w-full shrink-0 flex-col gap-4 p-6 xl:sticky xl:top-4 xl:w-96"
    >
      <div className="flex items-start justify-between gap-3">
        <p className="font-mono text-muted-foreground">{ticket.easyVistaReference}</p>
        <Button variant="ghost" size="sm" aria-label={t('Close details')} onClick={onClose}>
          <X aria-hidden="true" className="size-4" />
        </Button>
      </div>
      <h2 id="ticket-panel-title" ref={heading} tabIndex={-1} className="text-xl font-bold">
        {ticket.subject}
      </h2>
      <div className="flex flex-wrap gap-2">
        <StatusBadge status={ticket.status} />
        <PriorityBadge priority={ticket.priorityCode} />
      </div>
      <dl className="flex flex-col gap-3">
        <Field label={t('Received')}>{received}</Field>
        <Field label={t('Category')}>{category ?? '—'}</Field>
        {EASYVISTA_FIELDS.map(({ label, value }) => (
          <Field key={label} label={label}>
            {value(ticket) ?? '—'}
          </Field>
        ))}
      </dl>
      <Link to={`/tickets/${ticket.id}`} className={primaryLinkClass}>
        {t('Open the ticket')}
      </Link>
    </section>
  );
}
