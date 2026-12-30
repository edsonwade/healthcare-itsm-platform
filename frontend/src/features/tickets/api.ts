import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/authContext';
import { http } from '@/lib/api/http';
import { listFiltersToApiParams } from './schemas';
import type {
  Category,
  ExtractTextRequest,
  ExtractTextResponse,
  PageResponse,
  RegisterTicketRequest,
  StatusHistoryEntry,
  Tag,
  Ticket,
  TicketAttachment,
  TicketComment,
  TicketListFilters,
  TicketSummary,
  UpdateAttachmentMetadataRequest,
  UpdateTicketRequest,
} from './types';

/**
 * Ticket query keys. They follow the tuple shape of `lib/api/queryKeys.ts` but live here because
 * that file is outside TASK-023's allowed paths (same as the dashboard keys); a later task may
 * move them. `all` is the prefix every ticket view shares, so one invalidation refreshes them.
 */
export const ticketKeys = {
  all: ['tickets'] as const,
  lists: () => [...ticketKeys.all, 'list'] as const,
  list: (filters: TicketListFilters) => [...ticketKeys.lists(), filters] as const,
  detail: (id: string) => [...ticketKeys.all, 'detail', id] as const,
  history: (id: string) => [...ticketKeys.detail(id), 'status-history'] as const,
  comments: (id: string) => [...ticketKeys.detail(id), 'comments'] as const,
  attachments: (id: string) => [...ticketKeys.detail(id), 'attachments'] as const,
};

export const catalogKeys = {
  categories: ['catalog', 'categories'] as const,
  tags: ['catalog', 'tags'] as const,
};

const withSignal = (signal: AbortSignal | undefined) => (signal !== undefined ? { signal } : {});
const ticketPath = (id: string) => `/tickets/${encodeURIComponent(id)}`;

/** The signed-in user's profile time zone (dates are shown and typed in it). */
export function useUserTimeZone(): string {
  const { state } = useAuth();
  return state.status === 'authenticated'
    ? state.user.timeZone
    : Intl.DateTimeFormat().resolvedOptions().timeZone;
}

/** Only OWNER and ANALYST write; VIEWER is read-only (the backend answers 403 anyway). */
export function useCanWrite(): boolean {
  const { state } = useAuth();
  return state.status === 'authenticated' && state.user.role !== 'VIEWER';
}

export function useTickets(filters: TicketListFilters) {
  return useQuery({
    queryKey: ticketKeys.list(filters),
    queryFn: ({ signal }) =>
      http<PageResponse<TicketSummary>>(
        `/tickets?${listFiltersToApiParams(filters).toString()}`,
        withSignal(signal),
      ),
    // Keep the current page on screen while the next filters load.
    placeholderData: keepPreviousData,
  });
}

export function useTicket(id: string) {
  return useQuery({
    queryKey: ticketKeys.detail(id),
    queryFn: ({ signal }) => http<Ticket>(ticketPath(id), withSignal(signal)),
  });
}

export function useStatusHistory(id: string) {
  return useQuery({
    queryKey: ticketKeys.history(id),
    queryFn: ({ signal }) =>
      http<StatusHistoryEntry[]>(`${ticketPath(id)}/status-history`, withSignal(signal)),
  });
}

export function useComments(id: string) {
  return useQuery({
    queryKey: ticketKeys.comments(id),
    queryFn: ({ signal }) =>
      http<TicketComment[]>(`${ticketPath(id)}/comments`, withSignal(signal)),
  });
}

export function useAttachments(id: string) {
  return useQuery({
    queryKey: ticketKeys.attachments(id),
    queryFn: ({ signal }) =>
      http<TicketAttachment[]>(`${ticketPath(id)}/attachments`, withSignal(signal)),
  });
}

/** The active category tree (for names in the list and the form selects). */
export function useCategories() {
  return useQuery({
    queryKey: catalogKeys.categories,
    queryFn: ({ signal }) => http<Category[]>('/categories', withSignal(signal)),
    staleTime: 5 * 60_000,
  });
}

export function useTags() {
  return useQuery({
    queryKey: catalogKeys.tags,
    queryFn: ({ signal }) => http<Tag[]>('/tags', withSignal(signal)),
    staleTime: 5 * 60_000,
  });
}

export function useRegisterTicket() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (request: RegisterTicketRequest) =>
      http<Ticket>('/tickets', { method: 'POST', body: request }),
    onSuccess: async (ticket) => {
      queryClient.setQueryData(ticketKeys.detail(ticket.id), ticket);
      await queryClient.invalidateQueries({ queryKey: ticketKeys.lists() });
    },
  });
}

export function useUpdateTicket(id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (request: UpdateTicketRequest) =>
      http<Ticket>(ticketPath(id), { method: 'PUT', body: request }),
    onSuccess: async (ticket) => {
      queryClient.setQueryData(ticketKeys.detail(id), ticket);
      await queryClient.invalidateQueries({ queryKey: ticketKeys.lists() });
    },
  });
}

export function useUploadAttachment(id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (file: File) => {
      const form = new FormData();
      form.append('file', file);
      return http<TicketAttachment>(`${ticketPath(id)}/attachments`, {
        method: 'POST',
        body: form,
      });
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ticketKeys.attachments(id) });
    },
  });
}

/** Marks or unmarks a favorite (both idempotent, 204). */
export function useToggleFavorite() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, favorite }: { id: string; favorite: boolean }) =>
      http<undefined>(`${ticketPath(id)}/favorite`, { method: favorite ? 'PUT' : 'DELETE' }),
    onSuccess: async (_, { id }) => {
      await queryClient.invalidateQueries({ queryKey: ticketKeys.lists() });
      await queryClient.invalidateQueries({ queryKey: ticketKeys.detail(id), exact: true });
    },
  });
}

export function useAddComment(id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: string) =>
      http<TicketComment>(`${ticketPath(id)}/comments`, { method: 'POST', body: { body } }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ticketKeys.comments(id) });
    },
  });
}

/** Extracts text from an image attachment via local OCR (TASK-056, AC-3). */
export function useExtractAttachmentText(ticketId: string) {
  return useMutation({
    mutationFn: (attachmentId: string) =>
      http<{ extractedText: string }>(
        `${ticketPath(ticketId)}/attachments/${encodeURIComponent(attachmentId)}/extract-text`,
        { method: 'POST' },
      ),
  });
}

/** Saves the confirmed application, screen and extracted text on a photo attachment (TASK-056). */
export function useUpdateAttachmentMetadata(ticketId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      attachmentId,
      ...request
    }: UpdateAttachmentMetadataRequest & { attachmentId: string }) =>
      http<TicketAttachment>(
        `${ticketPath(ticketId)}/attachments/${encodeURIComponent(attachmentId)}`,
        { method: 'PATCH', body: request },
      ),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ticketKeys.attachments(ticketId) });
    },
  });
}

/** Extracts proposed ticket values from pasted text (TASK-054). Nothing is saved. */
export function useExtractText() {
  return useMutation({
    mutationFn: (request: ExtractTextRequest) =>
      http<ExtractTextResponse>('/tickets/extract-text', { method: 'POST', body: request }),
  });
}

/** Flattens the category tree into id → name (subcategories as "Parent / Child"). */
export function categoryNames(categories: readonly Category[] | undefined): Map<string, string> {
  const names = new Map<string, string>();
  (categories ?? []).forEach((category) => {
    names.set(category.id, category.name);
    category.subcategories.forEach((sub) => names.set(sub.id, `${category.name} / ${sub.name}`));
  });
  return names;
}
