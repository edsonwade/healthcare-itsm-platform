import {
  type InfiniteData,
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query';
import { http } from '@/lib/api/http';
import { queryKeys } from '@/lib/api/queryKeys';
import type { NotificationPage, UnreadCount } from './types';

export function useNotifications() {
  return useInfiniteQuery({
    queryKey: queryKeys.notifications.all,
    queryFn: async ({ pageParam }) => {
      return http<NotificationPage>(`/notifications?page=${String(pageParam)}&size=20`);
    },
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
  });
}

export function useUnreadCount(enabled = true) {
  return useQuery({
    queryKey: queryKeys.notifications.unreadCount(),
    queryFn: () => http<UnreadCount>('/notifications/unread-count'),
    enabled,
    refetchInterval: 60_000,
  });
}

export function useMarkRead() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => http<undefined>(`/notifications/${id}/read`, { method: 'PATCH' }),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: queryKeys.notifications.all });
      void qc.invalidateQueries({ queryKey: queryKeys.notifications.unreadCount() });
    },
  });
}

export function useMarkAllRead() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () => http<undefined>('/notifications/mark-all-read', { method: 'POST' }),
    onMutate: async () => {
      await qc.cancelQueries({ queryKey: queryKeys.notifications.all });
      qc.setQueryData<InfiniteData<NotificationPage>>(queryKeys.notifications.all, (old) =>
        old !== undefined
          ? {
              ...old,
              pages: old.pages.map((page) => ({
                ...page,
                content: page.content.map((n) => ({ ...n, read: true })),
              })),
            }
          : undefined,
      );
      qc.setQueryData<UnreadCount>(queryKeys.notifications.unreadCount(), { unreadCount: 0 });
    },
    onSettled: () => {
      void qc.invalidateQueries({ queryKey: queryKeys.notifications.all });
      void qc.invalidateQueries({ queryKey: queryKeys.notifications.unreadCount() });
    },
  });
}
