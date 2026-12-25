import { Archive, BookCheck, FilePen, type LucideIcon } from 'lucide-react';
import type { ArticleStatus } from './types';

/** Neutral like the ticket statuses: the label and the icon carry the meaning, not a hue. */
export const ARTICLE_STATUS_META: Record<
  ArticleStatus,
  { label: string; icon: LucideIcon; className: string }
> = {
  DRAFT: {
    label: 'Draft',
    icon: FilePen,
    className: 'border-dashed border-input bg-transparent text-foreground',
  },
  PUBLISHED: {
    label: 'Published',
    icon: BookCheck,
    className: 'border-border bg-muted text-foreground',
  },
  ARCHIVED: {
    label: 'Archived',
    icon: Archive,
    className: 'border-border bg-muted text-muted-foreground',
  },
};
