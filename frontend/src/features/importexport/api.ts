import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/authContext';
import { useUserTimeZone } from '@/features/tickets/api';
import type { PageResponse } from '@/features/tickets/types';
import { isApiError } from '@/lib/api/apiError';
import { http, httpFile } from '@/lib/api/http';
import { queryKeys } from '@/lib/api/queryKeys';
import { exportParams, isImporting } from './rules';
import type {
  DuplicateStrategy,
  ExportRequest,
  ImportJob,
  ImportRow,
  StatusMapping,
} from './types';

export const ROWS_PAGE_SIZE = 50;
const PROGRESS_INTERVAL_MS = 2_000;

const withSignal = (signal: AbortSignal | undefined) => (signal !== undefined ? { signal } : {});
const importPath = (id: string) => `/imports/${encodeURIComponent(id)}`;

export const errorText = (error: Error): string =>
  isApiError(error) ? (error.detail ?? error.title) : error.message;

/** Imports and exports hold personal data: owner only (the backend answers 403 to anyone else). */
export function useCanImportExport(): boolean {
  const { state } = useAuth();
  return state.status === 'authenticated' && state.user.role === 'OWNER';
}

/**
 * An import and its counts. Asked again every two seconds while rows are being imported, so the
 * page follows a long import to its end even when the proxy gives up on the confirm request.
 */
export function useImportJob(id: string, confirming: boolean) {
  return useQuery({
    queryKey: queryKeys.imports.job(id),
    queryFn: ({ signal }) => http<ImportJob>(importPath(id), withSignal(signal)),
    refetchInterval: ({ state }) =>
      confirming || (state.data !== undefined && isImporting(state.data))
        ? PROGRESS_INTERVAL_MS
        : false,
  });
}

/** `filter` is one of the values of PREVIEW_FILTERS or RESULT_FILTERS; `page` is 0-based. */
export function useImportRows(id: string, filter: string, page: number) {
  return useQuery({
    queryKey: queryKeys.imports.rows(id, filter, page),
    queryFn: ({ signal }) => {
      const params = new URLSearchParams(filter);
      params.set('page', String(page));
      params.set('size', String(ROWS_PAGE_SIZE));
      return http<PageResponse<ImportRow>>(
        `${importPath(id)}/rows?${params.toString()}`,
        withSignal(signal),
      );
    },
    placeholderData: keepPreviousData,
  });
}

export function usePreviewImport() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ file, timeZone }: { file: File; timeZone: string }) => {
      const form = new FormData();
      form.append('file', file);
      form.append('timeZone', timeZone);
      return http<ImportJob>('/imports/preview', { method: 'POST', body: form });
    },
    onSuccess: (job) => queryClient.setQueryData(queryKeys.imports.job(job.id), job),
  });
}

/** The rows are checked again with these meanings: the counts and the rows change. */
export function useMapStatuses(id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (mappings: StatusMapping[]) =>
      http<ImportJob>(`${importPath(id)}/status-mappings`, { method: 'POST', body: { mappings } }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: queryKeys.imports.job(id) }),
  });
}

/**
 * Answers when the import has ended. Whatever the answer was, everything is read again: the job, and
 * the board, dashboard, search and SLA that show the tickets.
 */
export function useConfirmImport(id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (duplicateStrategy: DuplicateStrategy) =>
      http<ImportJob>(`${importPath(id)}/confirm`, { method: 'POST', body: { duplicateStrategy } }),
    onSettled: () => queryClient.invalidateQueries(),
  });
}

/** Downloads the export and hands it to the browser as a file. */
export function useExportTickets() {
  const timeZone = useUserTimeZone();
  return useMutation({
    mutationFn: async (request: ExportRequest) => {
      const { fileName, content } = await httpFile(
        `/exports/tickets?${exportParams(request, timeZone).toString()}`,
      );
      const name = fileName ?? `tickets.${request.format}`;
      saveFile(content, name);
      return name;
    },
  });
}

function saveFile(content: Blob, name: string): void {
  const url = URL.createObjectURL(content);
  const link = document.createElement('a');
  link.href = url;
  link.download = name;
  link.click();
  // Not at once: the browser may still be starting the download.
  window.setTimeout(() => URL.revokeObjectURL(url), 10_000);
}
