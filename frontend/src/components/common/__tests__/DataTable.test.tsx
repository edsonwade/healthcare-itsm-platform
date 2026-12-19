import type { ColumnDef } from '@tanstack/react-table';
import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { axeViolations, renderInTheme, THEMES } from '@/test/a11y';
import { DataTable } from '../DataTable';
import { PriorityBadge } from '../PriorityBadge';
import type { PriorityCode } from '../statusMeta';

type Row = { id: string; reference: string; subject: string; priority: PriorityCode };

const rows: Row[] = [
  { id: '1', reference: 'I240003', subject: 'Printer offline', priority: 'P3' },
  { id: '2', reference: 'I240001', subject: 'VPN down', priority: 'P1' },
  { id: '3', reference: 'I240002', subject: 'Password reset', priority: 'P4' },
];

const columns: ColumnDef<Row>[] = [
  { accessorKey: 'reference', header: 'Reference' },
  { accessorKey: 'subject', header: 'Subject' },
  {
    accessorKey: 'priority',
    header: 'Priority',
    cell: ({ row }) => <PriorityBadge priority={row.original.priority} />,
  },
];

function bodyReferences(): string[] {
  const [, body] = screen.getAllByRole('rowgroup');
  if (body === undefined) throw new Error('table body not found');
  return within(body)
    .getAllByRole('row')
    .map((r) => within(r).getAllByRole('cell')[0]?.textContent ?? '');
}

describe('DataTable', () => {
  it('renders a named table with column headers and rows', () => {
    renderInTheme(
      <DataTable columns={columns} data={rows} caption="Tickets" getRowId={(r) => r.id} />,
      'day',
    );
    const table = screen.getByRole('table', { name: 'Tickets' });
    expect(within(table).getAllByRole('columnheader')).toHaveLength(3);
    expect(bodyReferences()).toEqual(['I240003', 'I240001', 'I240002']);
    expect(table).toHaveTextContent('P1 Critical');
  });

  it('sorts with the keyboard and exposes aria-sort', async () => {
    const user = userEvent.setup();
    renderInTheme(<DataTable columns={columns} data={rows} caption="Tickets" />, 'day');
    const header = screen.getByRole('columnheader', { name: 'Reference' });
    expect(header).toHaveAttribute('aria-sort', 'none');

    screen.getByRole('button', { name: 'Reference' }).focus();
    await user.keyboard('{Enter}');
    expect(header).toHaveAttribute('aria-sort', 'ascending');
    expect(bodyReferences()).toEqual(['I240001', 'I240002', 'I240003']);

    await user.keyboard(' ');
    expect(header).toHaveAttribute('aria-sort', 'descending');
    expect(bodyReferences()).toEqual(['I240003', 'I240002', 'I240001']);
  });

  it('has no sort buttons when sorting is disabled', () => {
    renderInTheme(
      <DataTable columns={columns} data={rows} caption="Tickets" enableSorting={false} />,
      'day',
    );
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
    expect(screen.getByRole('columnheader', { name: 'Reference' })).not.toHaveAttribute(
      'aria-sort',
    );
  });

  it('shows the loading skeleton while loading', () => {
    renderInTheme(<DataTable columns={columns} data={[]} caption="Tickets" isLoading />, 'day');
    expect(screen.getByRole('status')).toHaveTextContent('Loading tickets…');
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('shows the empty state with its next action', () => {
    renderInTheme(
      <DataTable
        columns={columns}
        data={[]}
        caption="Tickets"
        emptyTitle="No tickets match these filters"
        emptyAction={<button type="button">Clear filters</button>}
      />,
      'day',
    );
    expect(screen.getByText('No tickets match these filters')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Clear filters' })).toBeInTheDocument();
  });

  it('shows the error state with retry, taking precedence over loading', async () => {
    const onRetry = vi.fn();
    const user = userEvent.setup();
    renderInTheme(
      <DataTable
        columns={columns}
        data={[]}
        caption="Tickets"
        isLoading
        error="Service unavailable"
        onRetry={onRetry}
      />,
      'day',
    );
    expect(screen.getByRole('alert')).toHaveTextContent('Could not load tickets');
    expect(screen.getByRole('alert')).toHaveTextContent('Service unavailable');
    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(onRetry).toHaveBeenCalledOnce();
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    const { container } = renderInTheme(
      <DataTable columns={columns} data={rows} caption="Tickets" captionHidden />,
      theme,
    );
    expect(await axeViolations(container)).toEqual([]);
  });
});
