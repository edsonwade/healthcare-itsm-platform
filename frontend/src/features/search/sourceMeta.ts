import { BookOpen, CircleCheckBig, Microscope, Ticket } from 'lucide-react';
import type { VisualMeta } from '@/components/common/statusMeta';
import type { SearchHit, SearchSource } from './types';

/** Neutral like the ticket statuses: the label and the icon carry the meaning, not a hue. */
const className = 'border-border bg-muted text-foreground';

type SourceMeta = VisualMeta & {
  /** Label of the source filter. */
  plural: string;
  /** What `occurredAt` is for this source. */
  dateLabel: string;
  path: (hit: SearchHit) => string;
};

const ticketPath = (hit: SearchHit) => `/tickets/${hit.ticket?.id ?? hit.id}`;

export const SOURCE_META: Record<SearchSource, SourceMeta> = {
  TICKET: {
    label: 'Ticket',
    plural: 'Tickets',
    icon: Ticket,
    className,
    dateLabel: 'Received',
    path: ticketPath,
  },
  INVESTIGATION: {
    label: 'Investigation',
    plural: 'Investigations',
    icon: Microscope,
    className,
    dateLabel: 'Created',
    path: (hit) => `${ticketPath(hit)}?tab=investigations`,
  },
  RESOLUTION: {
    label: 'Resolution',
    plural: 'Resolutions',
    icon: CircleCheckBig,
    className,
    dateLabel: 'Resolved',
    path: (hit) => `${ticketPath(hit)}?tab=resolutions`,
  },
  ARTICLE: {
    label: 'Article',
    plural: 'Articles',
    icon: BookOpen,
    className,
    dateLabel: 'Created',
    path: (hit) => `/knowledge/${hit.id}`,
  },
};
