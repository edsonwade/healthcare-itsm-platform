import {
  flexRender,
  getCoreRowModel,
  getSortedRowModel,
  useReactTable,
  type ColumnDef,
  type SortingState,
} from '@tanstack/react-table';
import { ArrowDown, ArrowUp, ArrowUpDown } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { EmptyState } from './EmptyState';
import { ErrorState } from './ErrorState';
import { LoadingSkeleton } from './LoadingSkeleton';

export type DataTableProps<TData> = {
  columns: ColumnDef<TData>[];
  data: TData[];
  /** Accessible table name (rendered as <caption>). */
  caption: string;
  /** Hide the caption visually; it stays available to screen readers. */
  captionHidden?: boolean;
  isLoading?: boolean;
  /** Error message to show instead of the table (e.g. ProblemDetail.detail). */
  error?: string;
  onRetry?: () => void;
  emptyTitle?: string;
  emptyDescription?: string;
  emptyAction?: ReactNode;
  getRowId?: (row: TData, index: number) => string;
  /** Client-side sorting; server-sorted views (URL search params) pass `false`. */
  enableSorting?: boolean;
  className?: string;
};

const SORT_ARIA = { asc: 'ascending', desc: 'descending' } as const;

/**
 * Data table (TanStack Table v8) with the mandatory loading, empty and error states and
 * keyboard-operable sortable headers (buttons + aria-sort).
 */
export function DataTable<TData>({
  columns,
  data,
  caption,
  captionHidden = false,
  isLoading = false,
  error,
  onRetry,
  emptyTitle = 'Nothing to show yet',
  emptyDescription,
  emptyAction,
  getRowId,
  enableSorting = true,
  className,
}: DataTableProps<TData>) {
  const [sorting, setSorting] = useState<SortingState>([]);
  const t = useT();
  // TanStack Table returns new function references each render; the React Compiler lint rule
  // flags it as an incompatible library. Memoization is not relied upon here.
  // eslint-disable-next-line react-hooks/incompatible-library
  const table = useReactTable({
    data,
    columns,
    state: { sorting },
    onSortingChange: setSorting,
    enableSorting,
    getCoreRowModel: getCoreRowModel(),
    getSortedRowModel: getSortedRowModel(),
    ...(getRowId !== undefined ? { getRowId } : {}),
  });

  if (error !== undefined) {
    return (
      <ErrorState
        title={`${t('Could not load')} ${t(caption).toLowerCase()}`}
        description={error}
        {...(onRetry !== undefined ? { onRetry } : {})}
        className={className}
      />
    );
  }
  if (isLoading) {
    return (
      <LoadingSkeleton
        rows={5}
        label={`${t('Loading')} ${t(caption).toLowerCase()}…`}
        className={className}
      />
    );
  }
  if (data.length === 0) {
    return (
      <EmptyState
        title={emptyTitle}
        {...(emptyDescription !== undefined ? { description: emptyDescription } : {})}
        {...(emptyAction !== undefined ? { action: emptyAction } : {})}
        className={className}
      />
    );
  }

  return (
    <div className={cn('glass-panel w-full overflow-x-auto', className)}>
      <table className="w-full border-collapse text-left text-sm tabular-nums">
        <caption className={cn('px-4 py-3 text-left font-medium', captionHidden && 'sr-only')}>
          {t(caption)}
        </caption>
        <thead className="bg-muted/60">
          {table.getHeaderGroups().map((headerGroup) => (
            <tr key={headerGroup.id}>
              {headerGroup.headers.map((header) => {
                const sorted = header.column.getIsSorted();
                const canSort = header.column.getCanSort();
                const content = header.isPlaceholder
                  ? null
                  : typeof header.column.columnDef.header === 'string'
                    ? t(header.column.columnDef.header)
                    : flexRender(header.column.columnDef.header, header.getContext());
                const SortIcon =
                  sorted === 'asc' ? ArrowUp : sorted === 'desc' ? ArrowDown : ArrowUpDown;
                return (
                  <th
                    key={header.id}
                    scope="col"
                    className="whitespace-nowrap border-b px-4 py-2.5 text-xs font-semibold text-muted-foreground"
                    {...(canSort ? { 'aria-sort': sorted ? SORT_ARIA[sorted] : 'none' } : {})}
                  >
                    {canSort ? (
                      <button
                        type="button"
                        onClick={header.column.getToggleSortingHandler()}
                        className="inline-flex items-center gap-1.5 rounded-md hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                      >
                        {content}
                        <SortIcon aria-hidden="true" className="size-3.5" />
                      </button>
                    ) : (
                      content
                    )}
                  </th>
                );
              })}
            </tr>
          ))}
        </thead>
        <tbody>
          {table.getRowModel().rows.map((row) => (
            <tr key={row.id} className="border-b last:border-b-0 hover:bg-accent">
              {row.getVisibleCells().map((cell) => (
                <td key={cell.id} className="px-4 py-2.5 align-middle text-foreground">
                  {flexRender(cell.column.columnDef.cell, cell.getContext())}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
