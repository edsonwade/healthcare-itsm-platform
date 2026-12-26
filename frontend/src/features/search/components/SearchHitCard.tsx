import { Link } from 'react-router';
import { PriorityBadge, StatusBadge } from '@/components/common';
import { BADGE_BASE } from '@/components/common/statusMeta';
import { ArticleStatusBadge } from '@/features/knowledge/components/ArticleStatusBadge';
import { textLinkClass } from '@/features/tickets/components/linkStyles';
import { formatDateTime } from '@/features/tickets/format';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { SOURCE_META } from '../sourceMeta';
import type { SearchHit } from '../types';
import { Highlight } from './Highlight';

export type SearchHitCardProps = {
  hit: SearchHit;
  terms: readonly string[][];
  categoryName: string | undefined;
  timeZone: string;
};

/** One match: what it is, where it belongs, and the text around the searched words. */
export function SearchHitCard({ hit, terms, categoryName, timeZone }: SearchHitCardProps) {
  const { label, icon: Icon, className, dateLabel, path } = SOURCE_META[hit.source];
  const { ticket } = hit;
  return (
    <li className="glass-panel flex flex-col gap-2 p-4">
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
        <span className={cn(BADGE_BASE, className)}>
          <Icon aria-hidden="true" className="size-3.5 shrink-0" />
          <span>{tr(label)}</span>
        </span>
        <h2 className="min-w-0 break-words text-base">
          <Link to={path(hit)} className={textLinkClass}>
            <Highlight text={hit.title} terms={terms} />
          </Link>
        </h2>
      </div>
      {hit.excerpt !== null ? (
        <p className="break-words text-sm">
          <Highlight text={hit.excerpt} terms={terms} />
        </p>
      ) : null}
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
        {ticket !== null ? (
          <>
            <span className="min-w-0 break-words">
              <span className="font-mono text-foreground">
                <Highlight text={ticket.easyVistaReference} terms={terms} />
              </span>
              {/* The title of the other two already is the subject. */}
              {hit.source === 'INVESTIGATION' ? ` · ${ticket.subject}` : null}
            </span>
            <PriorityBadge priority={ticket.priorityCode} />
            <StatusBadge status={ticket.status} />
          </>
        ) : null}
        {hit.articleStatus !== null ? <ArticleStatusBadge status={hit.articleStatus} /> : null}
        {categoryName !== undefined ? <span>{categoryName}</span> : null}
        <span>
          {dateLabel}{' '}
          <time dateTime={hit.occurredAt}>{formatDateTime(hit.occurredAt, timeZone)}</time>
        </span>
      </div>
    </li>
  );
}
