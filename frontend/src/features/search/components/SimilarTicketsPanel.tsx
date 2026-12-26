import { History, Info } from 'lucide-react';
import { useId, useMemo } from 'react';
import { Link } from 'react-router';
import {
  EmptyState,
  ErrorState,
  LoadingSkeleton,
  PriorityBadge,
  SlaStateBadge,
} from '@/components/common';
import { BADGE_BASE } from '@/components/common/statusMeta';
import { ArticleStatusBadge } from '@/features/knowledge/components/ArticleStatusBadge';
import { Duration, Term, When } from '@/features/resolutions/components/details';
import { categoryNames, useCategories, useTags } from '@/features/tickets/api';
import { textLinkClass } from '@/features/tickets/components/linkStyles';
import { isApiError } from '@/lib/api/apiError';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { useSimilarTickets } from '../api';
import type { SimilarTicket } from '../types';

/**
 * Old resolved tickets like this one (Doc §3.15). For reference only: it links to them and offers
 * no way to apply their solution.
 */
export function SimilarTicketsPanel({
  ticketId,
  timeZone,
}: {
  ticketId: string;
  timeZone: string;
}) {
  const headingId = useId();
  const similar = useSimilarTickets(ticketId);
  return (
    <section aria-labelledby={headingId} className="flex flex-col gap-3 border-t pt-6">
      <div className="flex flex-wrap items-center gap-2">
        <h2 id={headingId} className="text-sm font-medium text-foreground">
          {tr('Similar resolved tickets')}
        </h2>
        <span className={cn(BADGE_BASE, 'border-border bg-muted text-foreground')}>
          <Info aria-hidden="true" className="size-3.5 shrink-0" />
          {tr('For reference only')}
        </span>
      </div>
      {similar.isPending ? (
        <LoadingSkeleton rows={3} label="Looking for similar tickets…" />
      ) : similar.isError ? (
        <ErrorState
          title="Could not look for similar tickets"
          description={
            isApiError(similar.error) ? (similar.error.detail ?? similar.error.title) : 'Try again.'
          }
          onRetry={() => void similar.refetch()}
        />
      ) : similar.data.length === 0 ? (
        <EmptyState
          icon={History}
          title="No similar resolved tickets"
          description="Cases are matched on the words of the subject and the error message."
          action={
            <Link to="/search" className={cn(textLinkClass, 'text-sm')}>
              {tr('Search all records')}
            </Link>
          }
        />
      ) : (
        <SimilarCases cases={similar.data} timeZone={timeZone} labelledBy={headingId} />
      )}
    </section>
  );
}

function SimilarCases({
  cases,
  timeZone,
  labelledBy,
}: {
  cases: readonly SimilarTicket[];
  timeZone: string;
  labelledBy: string;
}) {
  const categories = useCategories();
  const tags = useTags();
  const names = useMemo(() => categoryNames(categories.data), [categories.data]);
  return (
    <ol aria-labelledby={labelledBy} className="flex flex-col gap-3">
      {cases.map((past) => {
        const { sharedWords, sharedCategoryId, sharedTagIds } = past.match;
        const category = sharedCategoryId !== null ? names.get(sharedCategoryId) : undefined;
        const tagNames = sharedTagIds.flatMap(
          (id) => tags.data?.find((tag) => tag.id === id)?.name ?? [],
        );
        const reasons = [
          `${sharedWords.length === 1 ? 'word' : 'words'} ${sharedWords.join(', ')}`,
          ...(category !== undefined ? [`category ${category}`] : []),
          ...(tagNames.length > 0
            ? [`${tagNames.length === 1 ? 'tag' : 'tags'} ${tagNames.join(', ')}`]
            : []),
        ];
        return (
          <SimilarCase key={past.ticketId} past={past} reasons={reasons} timeZone={timeZone} />
        );
      })}
    </ol>
  );
}

function Missing({ text }: { text: string }) {
  return <span className="text-muted-foreground">{tr(text)}</span>;
}

const missing = <Missing text="Not recorded" />;

/** Long texts are cut: the whole case is one click away. */
function Text({ children, className }: { children: string; className?: string }) {
  return (
    <span className={cn('line-clamp-6 whitespace-pre-wrap break-words', className)}>
      {children}
    </span>
  );
}

function SimilarCase({
  past,
  reasons,
  timeZone,
}: {
  past: SimilarTicket;
  reasons: readonly string[];
  timeZone: string;
}) {
  const { resolution, articles } = past;
  return (
    <li className="glass-panel flex flex-col gap-4 p-4">
      <div className="flex flex-col gap-1.5">
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
          <span className="font-mono text-xs text-foreground">{past.easyVistaReference}</span>
          <PriorityBadge priority={past.priorityCode} />
        </div>
        <h3 className="min-w-0 break-words text-base">
          <Link to={`/tickets/${past.ticketId}?tab=resolutions`} className={textLinkClass}>
            {past.subject}
          </Link>
        </h3>
        <p className="break-words text-xs text-muted-foreground">
          <span className="font-medium text-foreground">Why it matches:</span> same{' '}
          {reasons.join(' · same ')}
        </p>
      </div>

      <dl className="grid gap-4 sm:grid-cols-2">
        <Term label="Original problem">
          {past.description !== null ? <Text>{past.description}</Text> : null}
          {past.errorMessage !== null ? (
            <Text className="mt-1 font-mono text-xs">{past.errorMessage}</Text>
          ) : null}
          {past.description === null && past.errorMessage === null ? missing : null}
        </Term>
        <Term label="Root cause">
          {resolution.rootCause !== null ? <Text>{resolution.rootCause}</Text> : missing}
        </Term>
        <Term label="Resolution">
          <Text>{resolution.summary}</Text>
          {resolution.solution !== null ? (
            <Text className="mt-1">{resolution.solution}</Text>
          ) : null}
        </Term>
        <Term label="Knowledge articles">
          {articles.length > 0 ? (
            <ul className="flex flex-col gap-1">
              {articles.map((article) => (
                <li key={article.id} className="flex flex-wrap items-center gap-2">
                  <Link
                    to={`/knowledge/${article.id}`}
                    className={cn(textLinkClass, 'min-w-0 break-words')}
                  >
                    {article.title}
                  </Link>
                  <ArticleStatusBadge status={article.status} />
                </li>
              ))}
            </ul>
          ) : (
            <Missing text="None" />
          )}
        </Term>
      </dl>

      <dl className="grid gap-4 border-t pt-3 sm:grid-cols-2 lg:grid-cols-4">
        <Term label="Time to resolve">
          <Duration seconds={resolution.calendarSeconds} />
        </Term>
        <Term label="SLA time used">
          {resolution.businessSeconds !== null ? (
            <Duration seconds={resolution.businessSeconds} />
          ) : (
            <span className="text-muted-foreground">—</span>
          )}
        </Term>
        <Term label="SLA outcome">
          <SlaStateBadge state={resolution.slaOutcome} />
        </Term>
        <Term label="Resolved">
          <When iso={resolution.resolvedAt} timeZone={timeZone} />
        </Term>
      </dl>
    </li>
  );
}
