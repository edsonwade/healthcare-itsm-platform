import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { Button } from '@/components/ui/button';
import { axeViolations, renderInTheme, THEMES } from '@/test/a11y';
import { EmptyState } from '../EmptyState';
import { ErrorState } from '../ErrorState';
import { LoadingSkeleton } from '../LoadingSkeleton';
import { PageHeader } from '../PageHeader';

describe('EmptyState', () => {
  it('shows the title, description and next action', () => {
    renderInTheme(
      <EmptyState
        title="No tickets yet"
        description="Register the first EasyVista ticket to start tracking it."
        action={<Button variant="primary">Quick register</Button>}
      />,
      'day',
    );
    expect(screen.getByText('No tickets yet')).toBeInTheDocument();
    expect(screen.getByText(/Register the first/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Quick register' })).toBeInTheDocument();
  });
});

describe('ErrorState', () => {
  it('is announced as an alert and retries on click and keyboard', async () => {
    const onRetry = vi.fn();
    const user = userEvent.setup();
    renderInTheme(<ErrorState description="The server is unavailable." onRetry={onRetry} />, 'day');

    expect(screen.getByRole('alert')).toHaveTextContent('Something went wrong');
    expect(screen.getByRole('alert')).toHaveTextContent('The server is unavailable.');

    await user.click(screen.getByRole('button', { name: 'Try again' }));
    await user.keyboard('{Enter}');
    expect(onRetry).toHaveBeenCalledTimes(2);
  });

  it('omits the retry button when no handler is given', () => {
    renderInTheme(<ErrorState title="Not allowed" />, 'day');
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });
});

describe('LoadingSkeleton', () => {
  it('exposes a busy status with an accessible label and the requested rows', () => {
    renderInTheme(<LoadingSkeleton rows={4} label="Loading tickets…" />, 'day');
    const status = screen.getByRole('status');
    expect(status).toHaveAttribute('aria-busy', 'true');
    expect(status).toHaveTextContent('Loading tickets…');
    expect(screen.getAllByTestId('skeleton-row')).toHaveLength(4);
  });
});

describe('PageHeader', () => {
  it('renders the single h1, description and actions', () => {
    renderInTheme(
      <PageHeader
        title="Tickets"
        description="All registered EasyVista tickets"
        actions={<Button variant="primary">Quick register</Button>}
      />,
      'night',
    );
    expect(screen.getByRole('heading', { level: 1, name: 'Tickets' })).toBeInTheDocument();
    expect(screen.getByText('All registered EasyVista tickets')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Quick register' })).toBeInTheDocument();
  });
});

describe('state components accessibility', () => {
  it.each(THEMES)('have no axe violations in the %s theme', async (theme) => {
    const { container } = renderInTheme(
      <div>
        <PageHeader title="Tickets" actions={<Button variant="primary">Quick register</Button>} />
        <EmptyState title="No tickets yet" action={<Button>Clear filters</Button>} />
        <ErrorState description="Timeout" onRetry={() => undefined} />
        <LoadingSkeleton />
      </div>,
      theme,
    );
    expect(await axeViolations(container)).toEqual([]);
  });
});
