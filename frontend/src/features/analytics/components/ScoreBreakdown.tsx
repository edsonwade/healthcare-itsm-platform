import { Gauge } from 'lucide-react';
import { EmptyState } from '@/components/common';
import { tr } from '@/lib/i18n';
import { points } from '../format';
import type { Score, ScoreComponent } from '../types';

/** How each component is worked out (backend `ScoreCalculator`, ADR-016). */
const COMPONENTS: Record<ScoreComponent, { label: string; meaning: string }> = {
  SLA: {
    label: 'SLA targets met',
    meaning: 'Higher priorities count more; every breach lowers it, also while still open.',
  },
  RESOLUTION: {
    label: 'Resolution time',
    meaning: '100 while the median ticket stays within its SLA target; twice the target gives 50.',
  },
  QUALITY: {
    label: 'Resolution quality',
    meaning: '100 minus the share of tickets that were reopened.',
  },
  EFFECTIVENESS: {
    label: 'Effectiveness',
    meaning: 'Share of resolutions that solved the ticket the first time.',
  },
  WORKLOAD: {
    label: 'Workload',
    meaning: 'Resolutions compared with your earlier periods, at most 100.',
  },
};

/** The overall score and the points each component adds to it (Doc §3.12, explainable). */
export function ScoreBreakdown({ score }: { score: Score | null }) {
  const unmeasured = score?.breakdown.some((part) => part.value === null) ?? false;
  return (
    <section aria-labelledby="score-heading" className="glass-panel flex flex-col gap-4 p-4">
      <h2 id="score-heading" className="font-display text-xl font-light text-foreground">
        {tr('Performance score')}
      </h2>
      {score === null ? (
        <EmptyState
          icon={Gauge}
          title="No score yet"
          description="The owner has not published the score weights. Every other figure on this page works without them."
          className="py-6"
        />
      ) : (
        <>
          <p className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
            <span
              data-testid="overall-score"
              className="font-display text-5xl font-light tabular-nums text-foreground"
            >
              {points(score.overall)}
            </span>
            <span className="text-sm text-muted-foreground">
              {score.overall === null
                ? 'Nothing to measure in this period.'
                : `out of 100, with weights version ${score.configVersion}`}
            </span>
          </p>
          <div
            className="overflow-x-auto"
            // Scrolls on narrow screens, so it must be reachable by keyboard.
            tabIndex={0}
            role="region"
            aria-label="Score breakdown table"
          >
            <table className="w-full min-w-[34rem] text-left text-sm">
              <caption className="sr-only">{tr('Score breakdown')}</caption>
              <thead className="text-xs text-muted-foreground">
                <tr>
                  <th scope="col" className="py-2 pr-4 font-medium">
                    {tr('Component')}
                  </th>
                  <th scope="col" className="px-2 py-2 text-right font-medium">
                    {tr('Value')}
                  </th>
                  <th scope="col" className="px-2 py-2 text-right font-medium">
                    {tr('Weight')}
                  </th>
                  <th scope="col" className="py-2 pl-2 text-right font-medium">
                    {tr('Points')}
                  </th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {score.breakdown.map((part) => (
                  <tr key={part.component}>
                    <th scope="row" className="py-2 pr-4 font-normal text-foreground">
                      {tr(COMPONENTS[part.component].label)}
                      <span className="block text-xs text-muted-foreground">
                        {tr(COMPONENTS[part.component].meaning)}
                      </span>
                    </th>
                    <td className="px-2 py-2 text-right tabular-nums">
                      {part.value === null ? 'No data' : points(part.value)}
                    </td>
                    <td className="px-2 py-2 text-right tabular-nums">
                      {/* Weights have up to four decimals; 0.07 * 100 is not exactly 7. */}
                      {Number((part.weight * 100).toFixed(2))}%
                    </td>
                    <td className="py-2 pl-2 text-right tabular-nums">
                      {points(part.contribution)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {unmeasured && score.overall !== null ? (
            <p className="text-xs text-muted-foreground">
              {tr(
                'A component without data is not guessed: its weight is shared among the others.',
              )}
            </p>
          ) : null}
        </>
      )}
    </section>
  );
}
