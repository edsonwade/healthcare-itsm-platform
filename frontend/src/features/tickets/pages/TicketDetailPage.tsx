import { ArrowLeft, Pencil } from 'lucide-react';
import { useMemo } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { ErrorState, LoadingSkeleton, PriorityBadge, StatusBadge } from '@/components/common';
import { InvestigationsTab } from '@/features/investigations/components/InvestigationsTab';
import { isApiError } from '@/lib/api/apiError';
import {
  categoryNames,
  useCanWrite,
  useCategories,
  useTags,
  useTicket,
  useUserTimeZone,
} from '../api';
import {
  AttachmentsTab,
  CommentsTab,
  OverviewTab,
  StatusHistoryTab,
} from '../components/DetailTabs';
import { FavoriteButton } from '../components/FavoriteButton';
import { secondaryLinkClass, textLinkClass } from '../components/linkStyles';
import { Tabs, type TabItem } from '../components/Tabs';

const TAB_KEYS = ['overview', 'history', 'investigations', 'comments', 'attachments'] as const;
type TabKey = (typeof TAB_KEYS)[number];
const isTabKey = (value: string | null): value is TabKey =>
  value !== null && (TAB_KEYS as readonly string[]).includes(value);

/** Ticket detail (Doc §3.2): header with priority/status, and tabs kept in `?tab=`. */
export function TicketDetailPage() {
  const { id = '' } = useParams();
  const [params, setParams] = useSearchParams();
  const tab: TabKey = isTabKey(params.get('tab')) ? (params.get('tab') as TabKey) : 'overview';
  const ticket = useTicket(id);
  const categories = useCategories();
  const tags = useTags();
  const timeZone = useUserTimeZone();
  const canWrite = useCanWrite();
  const names = useMemo(() => categoryNames(categories.data), [categories.data]);

  const back = (
    <Link to="/tickets" className={`${textLinkClass} inline-flex items-center gap-1 text-sm`}>
      <ArrowLeft aria-hidden="true" className="size-4" />
      All tickets
    </Link>
  );

  if (ticket.isPending) {
    return (
      <div className="flex flex-col gap-4 pt-3">
        {back}
        <LoadingSkeleton rows={6} label="Loading ticket…" className="glass-panel p-5" />
      </div>
    );
  }
  if (ticket.isError) {
    const notFound = isApiError(ticket.error) && ticket.error.status === 404;
    return (
      <div className="flex flex-col gap-4 pt-3">
        {back}
        <ErrorState
          title={notFound ? 'Ticket not found' : 'Could not load the ticket'}
          description={
            notFound
              ? 'It may have been registered under another reference.'
              : isApiError(ticket.error)
                ? (ticket.error.detail ?? ticket.error.title)
                : 'Try again.'
          }
          {...(notFound ? {} : { onRetry: () => void ticket.refetch() })}
        />
      </div>
    );
  }

  const current = ticket.data;
  const archived = current.status === 'ARCHIVED';
  const categoryName =
    (current.subcategoryId !== null ? names.get(current.subcategoryId) : undefined) ??
    (current.categoryId !== null ? names.get(current.categoryId) : undefined);

  const tabs: TabItem<TabKey>[] = [
    {
      key: 'overview',
      label: 'Overview',
      content: (
        <OverviewTab
          ticket={current}
          timeZone={timeZone}
          categoryName={categoryName}
          tags={tags.data}
        />
      ),
    },
    {
      key: 'history',
      label: 'Status history',
      content: <StatusHistoryTab ticketId={current.id} timeZone={timeZone} />,
    },
    {
      key: 'investigations',
      label: 'Investigations',
      content: (
        <InvestigationsTab
          ticketId={current.id}
          timeZone={timeZone}
          canWrite={canWrite}
          archived={archived}
        />
      ),
    },
    {
      key: 'comments',
      label: 'Comments',
      content: <CommentsTab ticketId={current.id} timeZone={timeZone} archived={archived} />,
    },
    {
      key: 'attachments',
      label: 'Attachments',
      content: <AttachmentsTab ticketId={current.id} timeZone={timeZone} />,
    },
  ];

  const selectTab = (key: TabKey) =>
    setParams(key === 'overview' ? {} : { tab: key }, { replace: true });

  return (
    <div className="flex flex-col gap-6 pt-3">
      {back}
      <header className="flex flex-col gap-3 md:flex-row md:items-start md:justify-between">
        <div className="min-w-0">
          <p className="font-mono text-sm text-muted-foreground">{current.easyVistaReference}</p>
          <h1 className="font-display text-3xl font-light tracking-tight text-foreground">
            {current.subject}
          </h1>
          <div className="mt-2 flex flex-wrap items-center gap-2">
            <PriorityBadge priority={current.priorityCode} />
            <StatusBadge status={current.status} />
          </div>
        </div>
        <div className="flex shrink-0 items-center gap-2">
          <FavoriteButton
            ticketId={current.id}
            reference={current.easyVistaReference}
            favorite={current.favorite}
          />
          {canWrite && !archived ? (
            <Link to={`/tickets/${current.id}/edit`} className={secondaryLinkClass}>
              <Pencil aria-hidden="true" className="size-4" />
              Edit
            </Link>
          ) : null}
        </div>
      </header>
      <Tabs label="Ticket sections" tabs={tabs} selected={tab} onSelect={selectTab} />
    </div>
  );
}
