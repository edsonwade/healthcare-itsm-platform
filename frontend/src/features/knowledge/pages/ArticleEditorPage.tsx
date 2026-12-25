import { useState, type ReactNode } from 'react';
import { useNavigate, useParams } from 'react-router';
import { ErrorState, LoadingSkeleton, PageHeader } from '@/components/common';
import { useCanWrite, useCategories, useTags } from '@/features/tickets/api';
import type { Category, Tag } from '@/features/tickets/types';
import { isApiError } from '@/lib/api/apiError';
import { useArticle, useCreateArticle, useUpdateArticle } from '../api';
import { ArticleEditor } from '../components/ArticleEditor';
import type { Article } from '../types';

/** `/knowledge/new` and `/knowledge/:id/edit`. */
export function ArticleEditorPage() {
  const { id } = useParams();
  const canWrite = useCanWrite();
  if (!canWrite) {
    return (
      <Page title={id === undefined ? 'New article' : 'Edit article'}>
        <Notice>Your role is read-only: you cannot write articles.</Notice>
      </Page>
    );
  }
  // The key starts the editor again when the address changes to another article.
  return id === undefined ? <NewArticle /> : <EditArticle key={id} id={id} />;
}

function NewArticle() {
  const navigate = useNavigate();
  const create = useCreateArticle();
  return (
    <Page title="New article" description="It is saved as a draft until you publish it.">
      <WithCatalog>
        {(categories, tags) => (
          <ArticleEditor
            categories={categories}
            tags={tags}
            onCancel={() => void navigate('/knowledge')}
            submit={async (request) => {
              const article = await create.mutateAsync(request);
              await navigate(`/knowledge/${article.id}`);
            }}
          />
        )}
      </WithCatalog>
    </Page>
  );
}

function EditArticle({ id }: { id: string }) {
  const navigate = useNavigate();
  const query = useArticle(id);
  const update = useUpdateArticle(id);
  /**
   * The article as it was when the editor opened. Later background reads must not replace what is
   * being typed; if someone else saves meanwhile, the old version makes the server answer 409.
   */
  const [base, setBase] = useState<{ article: Article; opened: number } | null>(null);
  if (base === null && query.data !== undefined && !query.isFetching) {
    setBase({ article: query.data, opened: 0 });
  }

  if (base === null) {
    if (query.isError && !query.isFetching) {
      const notFound = isApiError(query.error) && query.error.status === 404;
      return (
        <Page title="Edit article">
          <ErrorState
            title={notFound ? 'Article not found' : 'Could not load the article'}
            description={
              isApiError(query.error) ? (query.error.detail ?? query.error.title) : 'Try again.'
            }
            {...(notFound ? {} : { onRetry: () => void query.refetch() })}
          />
        </Page>
      );
    }
    return (
      <Page title="Edit article">
        <LoadingSkeleton rows={6} label="Loading article…" className="glass-panel p-5" />
      </Page>
    );
  }

  const { article, opened } = base;
  const reload = async () => {
    const { data, isSuccess } = await query.refetch();
    // On a failure the text stays on screen, with the message that asked for the reload.
    if (isSuccess) setBase({ article: data, opened: opened + 1 });
  };

  return (
    <Page title="Edit article" description={article.title}>
      {article.status === 'ARCHIVED' ? (
        <Notice>Archived articles cannot be edited. Restore it first.</Notice>
      ) : (
        <WithCatalog>
          {(categories, tags) => (
            <ArticleEditor
              key={opened}
              article={article}
              categories={categories}
              tags={tags}
              onCancel={() => void navigate(`/knowledge/${id}`)}
              onReload={() => void reload()}
              submit={async (request) => {
                await update.mutateAsync({ ...request, version: article.version });
                await navigate(`/knowledge/${id}`);
              }}
            />
          )}
        </WithCatalog>
      )}
    </Page>
  );
}

type PageProps = { title: string; description?: string; children: ReactNode };

function Page({ title, description, children }: PageProps) {
  return (
    <div className="flex max-w-3xl flex-col gap-6 pt-3">
      <PageHeader title={title} {...(description !== undefined ? { description } : {})} />
      {children}
    </div>
  );
}

function Notice({ children }: { children: ReactNode }) {
  return (
    <p role="alert" className="text-sm text-muted-foreground">
      {children}
    </p>
  );
}

/**
 * Waits for the categories and tags: a select or checkbox rendered before its options exist would
 * not show the article's current choice.
 */
function WithCatalog({
  children,
}: {
  children: (categories: readonly Category[], tags: readonly Tag[]) => ReactNode;
}) {
  const categories = useCategories();
  const tags = useTags();
  if (categories.data !== undefined && tags.data !== undefined) {
    return <div className="glass-panel p-5">{children(categories.data, tags.data)}</div>;
  }
  const failed = categories.isError ? categories : tags.isError ? tags : null;
  if (failed !== null) {
    return (
      <ErrorState
        title="Could not load the categories and tags"
        description={
          isApiError(failed.error) ? (failed.error.detail ?? failed.error.title) : 'Try again.'
        }
        onRetry={() => void failed.refetch()}
      />
    );
  }
  return <LoadingSkeleton rows={6} label="Loading the form…" className="glass-panel p-5" />;
}
