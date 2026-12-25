import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ticketKeys } from '@/features/tickets/api';
import {
  DEFAULT_FILTERS as DEFAULT_TICKET_FILTERS,
  listFiltersToApiParams,
} from '@/features/tickets/schemas';
import type { PageResponse, TicketSummary } from '@/features/tickets/types';
import { http } from '@/lib/api/http';
import { filtersToApiParams } from './schemas';
import type {
  Article,
  ArticleFilters,
  ArticleRequest,
  ArticleSummary,
  UpdateArticleRequest,
} from './types';

/** Same tuple shape as `lib/api/queryKeys.ts`, which is outside TASK-038's allowed paths. */
export const knowledgeKeys = {
  all: ['knowledge'] as const,
  lists: () => [...knowledgeKeys.all, 'list'] as const,
  list: (filters: ArticleFilters) => [...knowledgeKeys.lists(), filters] as const,
  detail: (id: string) => [...knowledgeKeys.all, 'detail', id] as const,
};

const articlePath = (id: string) => `/knowledge-articles/${encodeURIComponent(id)}`;

export function useArticles(filters: ArticleFilters) {
  return useQuery({
    queryKey: knowledgeKeys.list(filters),
    queryFn: ({ signal }) =>
      http<PageResponse<ArticleSummary>>(
        `/knowledge-articles?${filtersToApiParams(filters).toString()}`,
        { signal },
      ),
    placeholderData: keepPreviousData,
  });
}

export function useArticle(id: string) {
  return useQuery({
    queryKey: knowledgeKeys.detail(id),
    queryFn: ({ signal }) => http<Article>(articlePath(id), { signal }),
  });
}

/** Puts a saved article on screen and refreshes the lists, without waiting for them. */
function useStoreArticle() {
  const queryClient = useQueryClient();
  return (article: Article) => {
    queryClient.setQueryData(knowledgeKeys.detail(article.id), article);
    void queryClient.invalidateQueries({ queryKey: knowledgeKeys.lists() });
  };
}

export function useCreateArticle() {
  const store = useStoreArticle();
  return useMutation({
    mutationFn: (request: ArticleRequest) =>
      http<Article>('/knowledge-articles', { method: 'POST', body: request }),
    onSuccess: store,
  });
}

/** A draft filled in by the server from the ticket's resolution and latest investigation. */
export function useCreateArticleFromTicket() {
  const queryClient = useQueryClient();
  const store = useStoreArticle();
  return useMutation({
    mutationFn: (ticketId: string) =>
      http<Article>(`/tickets/${encodeURIComponent(ticketId)}/knowledge-articles`, {
        method: 'POST',
      }),
    onSuccess: store,
    // A 409 means the ticket is not resolved any more: whatever shows it is out of date.
    onError: () => {
      void queryClient.invalidateQueries({ queryKey: ticketKeys.all });
    },
  });
}

export function useUpdateArticle(id: string) {
  const store = useStoreArticle();
  return useMutation({
    mutationFn: (request: UpdateArticleRequest) =>
      http<Article>(articlePath(id), { method: 'PUT', body: request }),
    onSuccess: store,
  });
}

export type ArticleAction = 'publish' | 'archive' | 'unarchive';

export function useChangeArticleStatus(id: string) {
  const queryClient = useQueryClient();
  const store = useStoreArticle();
  return useMutation({
    mutationFn: ({ action, version }: { action: ArticleAction; version: number }) =>
      http<Article>(`${articlePath(id)}/${action}`, { method: 'POST', body: { version } }),
    onSuccess: store,
    // A 409 means the article on screen is out of date: read it again before reporting.
    onError: () => queryClient.invalidateQueries({ queryKey: knowledgeKeys.detail(id) }),
  });
}

/**
 * Tickets to pick from, last updated first; `q` null does not search yet. The key sits under the
 * ticket lists, so whatever refreshes those refreshes this too.
 */
export function useTicketSearch(q: string | null, resolvedOnly: boolean) {
  return useQuery({
    queryKey: [...ticketKeys.lists(), 'article-picker', { q, resolvedOnly }] as const,
    queryFn: ({ signal }) => {
      const params = listFiltersToApiParams({
        ...DEFAULT_TICKET_FILTERS,
        q: q ?? '',
        statuses: resolvedOnly ? ['RESOLVED'] : [],
        sort: 'updatedAt',
      });
      return http<PageResponse<TicketSummary>>(`/tickets?${params.toString()}`, { signal });
    },
    enabled: q !== null,
  });
}
