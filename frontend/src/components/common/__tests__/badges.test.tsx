import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { axeViolations, renderInTheme, THEMES } from '@/test/a11y';
import { PriorityBadge } from '../PriorityBadge';
import { SlaStateBadge } from '../SlaStateBadge';
import {
  PRIORITY_META,
  SLA_STATE_META,
  TICKET_STATUS_META,
  type PriorityCode,
  type SlaState,
  type TicketStatus,
} from '../statusMeta';
import { StatusBadge } from '../StatusBadge';

const PRIORITIES = Object.keys(PRIORITY_META) as PriorityCode[];
const STATUSES = Object.keys(TICKET_STATUS_META) as TicketStatus[];
const SLA_STATES = Object.keys(SLA_STATE_META) as SlaState[];

/** "Color never sole indicator": a badge must carry visible text and an icon. */
function expectTextAndIcon(badge: HTMLElement, text: string) {
  expect(badge).toHaveTextContent(text);
  const icon = badge.querySelector('svg');
  expect(icon).not.toBeNull();
  expect(icon).toHaveAttribute('aria-hidden', 'true');
}

describe('PriorityBadge', () => {
  it.each([
    ['P1', 'P1 Critical'],
    ['P2', 'P2 High'],
    ['P3', 'P3 Medium'],
    ['P4', 'P4 Low'],
    ['P5', 'P5 Very low'],
  ] as const)('%s shows "%s" with an icon', (priority, text) => {
    const { container } = renderInTheme(<PriorityBadge priority={priority} />, 'day');
    expectTextAndIcon(container.firstElementChild as HTMLElement, text);
  });

  it('uses distinct icons per priority, so priorities differ without color', () => {
    const icons = new Set(PRIORITIES.map((p) => PRIORITY_META[p].icon));
    expect(icons.size).toBe(PRIORITIES.length);
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    const { container } = renderInTheme(
      <div>
        {PRIORITIES.map((p) => (
          <PriorityBadge key={p} priority={p} />
        ))}
      </div>,
      theme,
    );
    expect(await axeViolations(container)).toEqual([]);
  });
});

describe('StatusBadge', () => {
  it.each(STATUSES)('%s shows its label with an icon', (status) => {
    const { container } = renderInTheme(<StatusBadge status={status} />, 'day');
    expectTextAndIcon(container.firstElementChild as HTMLElement, TICKET_STATUS_META[status].label);
  });

  it('uses distinct icons per status', () => {
    expect(new Set(STATUSES.map((s) => TICKET_STATUS_META[s].icon)).size).toBe(STATUSES.length);
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    const { container } = renderInTheme(
      <div>
        {STATUSES.map((s) => (
          <StatusBadge key={s} status={s} />
        ))}
      </div>,
      theme,
    );
    expect(await axeViolations(container)).toEqual([]);
  });
});

describe('SlaStateBadge', () => {
  it.each(SLA_STATES)('%s shows its label with an icon', (state) => {
    const { container } = renderInTheme(<SlaStateBadge state={state} />, 'day');
    expectTextAndIcon(container.firstElementChild as HTMLElement, SLA_STATE_META[state].label);
  });

  it('uses distinct icons per SLA state', () => {
    expect(new Set(SLA_STATES.map((s) => SLA_STATE_META[s].icon)).size).toBe(SLA_STATES.length);
  });

  it('shows the overdue time for a breached SLA, outside the live region', () => {
    const { container } = renderInTheme(
      <SlaStateBadge state="BREACHED" overdue="2d 03h 15m" announce />,
      'night',
    );
    const badge = container.firstElementChild as HTMLElement;
    expect(badge).toHaveTextContent('Breached · 2d 03h 15m overdue');
    const live = badge.querySelector('[aria-live="polite"]');
    expect(live).toHaveTextContent('Breached');
    expect(live).not.toHaveTextContent('overdue');
  });

  it('ignores overdue for states other than BREACHED', () => {
    renderInTheme(<SlaStateBadge state="CRITICAL" overdue="1h" />, 'day');
    expect(screen.queryByText(/overdue/)).not.toBeInTheDocument();
  });

  it('shows a paused indicator as text and icon', () => {
    const { container } = renderInTheme(<SlaStateBadge state="APPROACHING" paused />, 'day');
    const badge = container.firstElementChild as HTMLElement;
    expect(badge).toHaveTextContent('Approaching (paused)');
    expect(badge.querySelectorAll('svg')).toHaveLength(2);
  });

  it('links to the SLA settings when not configured', () => {
    renderInTheme(<SlaStateBadge state="NOT_CONFIGURED" settingsHref="/settings/sla" />, 'day');
    expect(screen.getByRole('link', { name: 'SLA not configured' })).toHaveAttribute(
      'href',
      '/settings/sla',
    );
  });

  it('only the CRITICAL state pulses, and only when motion is allowed', () => {
    for (const state of SLA_STATES) {
      const pulses = SLA_STATE_META[state].className.includes('animate-sla-pulse');
      expect(pulses).toBe(state === 'CRITICAL');
    }
    expect(SLA_STATE_META.CRITICAL.className).toContain('motion-safe:animate-sla-pulse');
  });

  it('is not a live region unless asked to announce', () => {
    const { container } = renderInTheme(<SlaStateBadge state="WITHIN_SLA" />, 'day');
    expect(container.querySelector('[aria-live]')).toBeNull();
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    const { container } = renderInTheme(
      <div>
        {SLA_STATES.map((s) => (
          <SlaStateBadge key={s} state={s} settingsHref="/settings/sla" announce />
        ))}
        <SlaStateBadge state="BREACHED" overdue="4h 10m" />
        <SlaStateBadge state="WITHIN_SLA" paused />
      </div>,
      theme,
    );
    expect(await axeViolations(container)).toEqual([]);
  });
});
