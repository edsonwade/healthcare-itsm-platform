import { Archive, ArchiveRestore, ArrowLeft, BookCheck, Pencil } from 'lucide-react';
import { useRef, useState, type ReactNode } from 'react';
import { flushSync } from 'react-dom';
import { Link, useParams } from 'react-router';
import { ErrorState, LoadingSkeleton, StatusBadge } from '@/components/common';
import { Button } from '@/components/ui/button';
import { useCanWrite, useCategories, useTags, useUserTimeZone } from '@/features/tickets/api';
import { FormAlert } from '@/features/tickets/components/fields';
import { secondaryLinkClass, textLinkClass } from '@/features/tickets/components/linkStyles';
import { formatDateTime } from '@/features/tickets/format';
import { isApiError } from '@/lib/api/apiError';
import { tr } from '@/lib/i18n';
import { useArticle, useChangeArticleStatus, type ArticleAction } from '../api';
import { ArticleStatusBadge } from '../components/ArticleStatusBadge';
import { Markdown } from '../components/Markdown';
import { ModalDialog } from '../components/ModalDialog';
import { ARTICLE_SECTIONS } from '../schemas';
import type { Article } from '../types';

/** One article: its text sections, related tickets, and the publish and archive actions. */
export function ArticleDetailPage() {
  const { id = '' } = useParams();
  const article = useArticle(id);

  return (
    <div className="flex flex-col gap-6 pt-3">
      <Link
        to="/knowledge"
        className={`${textLinkClass} inline-flex items-center gap-1 self-start text-sm`}
      >
        <ArrowLeft aria-hidden="true" className="size-4" />
        {tr('All articles')}
      </Link>
      {article.data !== undefined ? (
        // The key drops a message or an open dialog when another article is shown.
        <ArticleView key={id} article={article.data} />
      ) : article.isPending ? (
        <LoadingSkeleton rows={6} label="Loading article…" className="glass-panel p-5" />
      ) : (
        <LoadError error={article.error} onRetry={() => void article.refetch()} />
      )}
    </div>
  );
}

function LoadError({ error, onRetry }: { error: unknown; onRetry: () => void }) {
  if (isApiError(error) && error.status === 404) {
    return <ErrorState title="Article not found" description="The link may be incomplete." />;
  }
  return (
    <ErrorState
      title="Could not load the article"
      description={isApiError(error) ? (error.detail ?? error.title) : 'Try again.'}
      onRetry={onRetry}
    />
  );
}

function ArticleView({ article }: { article: Article }) {
  const canWrite = useCanWrite();
  const change = useChangeArticleStatus(article.id);
  const [confirming, setConfirming] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const headingRef = useRef<HTMLHeadingElement>(null);

  const run = async (action: ArticleAction) => {
    let failure: string | null = null;
    try {
      await change.mutateAsync({ action, version: article.version });
    } catch (cause) {
      failure = !isApiError(cause)
        ? 'The article could not be changed. Try again.'
        : cause.status === 409
          ? 'The article had changed since you opened it, so nothing was done. Check it and try again.'
          : (cause.detail ?? cause.title);
    }
    // The button used may be gone now, so focus goes to the heading; the modal must have closed
    // first, or the browser refuses to focus anything outside it.
    flushSync(() => {
      setConfirming(false);
      setError(failure);
    });
    headingRef.current?.focus();
  };

  const filled = ARTICLE_SECTIONS.filter(({ field }) => article[field] !== null);
  const empty = ARTICLE_SECTIONS.filter(({ field }) => article[field] === null);

  return (
    <article className="flex flex-col gap-6">
      <header className="flex flex-col gap-3 md:flex-row md:items-start md:justify-between">
        <div className="min-w-0">
          <h1
            ref={headingRef}
            tabIndex={-1}
            className="break-words font-display text-3xl font-light tracking-tight text-foreground focus:outline-none"
          >
            {article.title}
          </h1>
          <div className="mt-2">
            <ArticleStatusBadge status={article.status} />
          </div>
        </div>
        {canWrite ? (
          <div className="flex shrink-0 flex-wrap items-center gap-2">
            {article.status === 'ARCHIVED' ? (
              <Button disabled={change.isPending} onClick={() => void run('unarchive')}>
                <ArchiveRestore aria-hidden="true" className="size-4" />
                Restore
              </Button>
            ) : (
              <>
                <Button
                  variant="ghost"
                  disabled={change.isPending}
                  onClick={() => setConfirming(true)}
                >
                  <Archive aria-hidden="true" className="size-4" />
                  Archive
                </Button>
                <Link to={`/knowledge/${article.id}/edit`} className={secondaryLinkClass}>
                  <Pencil aria-hidden="true" className="size-4" />
                  {tr('Edit')}
                </Link>
              </>
            )}
            {article.status === 'DRAFT' ? (
              <Button
                variant="primary"
                disabled={change.isPending}
                onClick={() => void run('publish')}
              >
                <BookCheck aria-hidden="true" className="size-4" />
                Publish
              </Button>
            ) : null}
          </div>
        ) : null}
      </header>

      {error !== null ? <FormAlert>{error}</FormAlert> : null}

      <div className="grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_20rem]">
        <div className="glass-panel flex min-w-0 flex-col gap-6 p-5">
          {article.summary !== null ? (
            <p className="whitespace-pre-wrap break-words text-base">{article.summary}</p>
          ) : null}
          {filled.map(({ field, label }) => (
            <section key={field} aria-labelledby={`article-${field}`} className="min-w-0">
              <h2 id={`article-${field}`} className="mb-2 font-display text-xl font-light">
                {tr(label)}
              </h2>
              <Markdown source={article[field] ?? ''} />
            </section>
          ))}
          {filled.length === 0 && article.summary === null ? (
            <p className="text-sm text-muted-foreground">{tr('This article has no text yet.')}</p>
          ) : null}
          {canWrite && article.status === 'DRAFT' && filled.length > 0 && empty.length > 0 ? (
            <p className="text-sm text-muted-foreground">
              Still empty: {empty.map(({ label }) => label).join(', ')}.
            </p>
          ) : null}
        </div>
        <ArticleFacts article={article} />
      </div>

      {confirming ? (
        <ModalDialog
          title="Archive this article?"
          description="It leaves the list and the search, and cannot be edited. You can restore it at any time."
          pending={change.isPending}
          onCancel={() => setConfirming(false)}
        >
          <div className="flex justify-end gap-2">
            <Button
              variant="ghost"
              disabled={change.isPending}
              onClick={() => setConfirming(false)}
            >
              Cancel
            </Button>
            <Button disabled={change.isPending} onClick={() => void run('archive')}>
              {change.isPending ? 'Archiving…' : 'Archive article'}
            </Button>
          </div>
        </ModalDialog>
      ) : null}
    </article>
  );
}

function Fact({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-col gap-0.5">
      <dt className="text-xs font-medium text-muted-foreground">{tr(label)}</dt>
      <dd className="break-words text-sm">{children}</dd>
    </div>
  );
}

function ArticleFacts({ article }: { article: Article }) {
  const timeZone = useUserTimeZone();
  const categories = useCategories();
  const tags = useTags();
  const when = (iso: string) => <time dateTime={iso}>{formatDateTime(iso, timeZone)}</time>;
  const category = categories.data?.find(({ id }) => id === article.categoryId)?.name;
  const tagNames = article.tagIds.map((id) => tags.data?.find((tag) => tag.id === id)?.name ?? '…');

  return (
    <aside aria-label="About this article" className="glass-panel flex flex-col gap-5 p-5">
      <dl className="flex flex-col gap-3">
        <Fact label="Category">{category ?? (article.categoryId === null ? '—' : '…')}</Fact>
        <Fact label="Tags">{tagNames.length > 0 ? tagNames.join(', ') : '—'}</Fact>
        <Fact label="Published">
          {article.publishedAt !== null ? when(article.publishedAt) : 'Not yet'}
        </Fact>
        <Fact label="Last updated">
          {when(article.updatedAt)} by {article.updatedBy}
        </Fact>
        <Fact label="Created">
          {when(article.createdAt)} by {article.createdBy}
        </Fact>
      </dl>
      <section aria-labelledby="article-tickets">
        <h2 id="article-tickets" className="mb-2 text-sm font-medium">
          {tr('Related tickets')}
        </h2>
        {article.relatedTickets.length === 0 ? (
          <p className="text-sm text-muted-foreground">{tr('None.')}</p>
        ) : (
          <ul aria-labelledby="article-tickets" className="flex flex-col gap-3">
            {article.relatedTickets.map((ticket) => (
              <li key={ticket.id} className="flex flex-col items-start gap-1 text-sm">
                <span className="flex flex-wrap items-center gap-2">
                  <Link to={`/tickets/${ticket.id}`} className={`${textLinkClass} font-mono`}>
                    {ticket.easyVistaReference}
                  </Link>
                  <StatusBadge status={ticket.status} />
                </span>
                <span className="break-words text-muted-foreground">{ticket.subject}</span>
                {ticket.id === article.sourceTicketId ? (
                  <span className="text-xs text-muted-foreground">
                    {tr('This article was created from it')}
                  </span>
                ) : null}
              </li>
            ))}
          </ul>
        )}
      </section>
    </aside>
  );
}
