import { useId, type ReactNode } from 'react';
import { tr } from '@/lib/i18n';

export type ChartFigureProps = {
  title: string;
  /** One-sentence text summary of what the chart shows (read by everyone, not only AT). */
  summary: string;
  /** Column headers and rows of the data table offered to assistive technology. */
  columns: string[];
  rows: (string | number)[][];
  children: ReactNode;
};

/**
 * Accessible chart frame: heading, visible text summary and a screen-reader data table; the
 * SVG chart itself is hidden from assistive technology (enterprise-ui-ux skill).
 */
export function ChartFigure({ title, summary, columns, rows, children }: ChartFigureProps) {
  const id = useId();
  return (
    <figure aria-labelledby={`${id}-title`} className="glass-panel flex flex-col gap-2 p-4">
      <h2 id={`${id}-title`} className="font-display text-xl font-light text-foreground">
        {tr(title)}
      </h2>
      <figcaption className="text-sm text-muted-foreground">{summary}</figcaption>
      <div aria-hidden="true" className="h-56 w-full">
        {children}
      </div>
      <table className="sr-only">
        <caption>{title}</caption>
        <thead>
          <tr>
            {columns.map((column) => (
              <th key={column} scope="col">
                {column}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={String(row[0])}>
              {row.map((cell, index) =>
                index === 0 ? (
                  <th key={index} scope="row">
                    {cell}
                  </th>
                ) : (
                  <td key={index}>{cell}</td>
                ),
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </figure>
  );
}
