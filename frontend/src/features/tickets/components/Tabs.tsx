import { useId, useRef, type KeyboardEvent, type ReactNode } from 'react';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';

export type TabItem<K extends string> = { key: K; label: string; content: ReactNode };

export type TabsProps<K extends string> = {
  label: string;
  tabs: readonly TabItem<K>[];
  selected: K;
  onSelect: (key: K) => void;
};

/**
 * WAI-ARIA tabs (automatic activation): arrow keys, Home and End move between tabs; only the
 * selected tab is in the tab order. The selected tab is controlled (kept in the URL by the page).
 */
export function Tabs<K extends string>({ label, tabs, selected, onSelect }: TabsProps<K>) {
  const id = useId();
  const refs = useRef(new Map<K, HTMLButtonElement>());

  const move = (event: KeyboardEvent, index: number) => {
    const last = tabs.length - 1;
    const target =
      event.key === 'ArrowRight'
        ? index === last
          ? 0
          : index + 1
        : event.key === 'ArrowLeft'
          ? index === 0
            ? last
            : index - 1
          : event.key === 'Home'
            ? 0
            : event.key === 'End'
              ? last
              : null;
    if (target === null) return;
    event.preventDefault();
    const tab = tabs[target];
    if (tab === undefined) return;
    onSelect(tab.key);
    refs.current.get(tab.key)?.focus();
  };

  const active = tabs.find((tab) => tab.key === selected) ?? tabs[0];

  return (
    <div className="flex flex-col gap-4">
      <div role="tablist" aria-label={tr(label)} className="flex flex-wrap gap-1 border-b">
        {tabs.map((tab, index) => {
          const isSelected = tab.key === active?.key;
          return (
            <button
              key={tab.key}
              ref={(node) => {
                if (node === null) refs.current.delete(tab.key);
                else refs.current.set(tab.key, node);
              }}
              type="button"
              role="tab"
              id={`${id}-tab-${tab.key}`}
              aria-selected={isSelected}
              aria-controls={`${id}-panel-${tab.key}`}
              tabIndex={isSelected ? 0 : -1}
              onClick={() => onSelect(tab.key)}
              onKeyDown={(event) => move(event, index)}
              className={cn(
                '-mb-px border-b-2 px-3 py-2 text-sm font-medium transition-colors',
                'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring',
                isSelected
                  ? 'border-foreground text-foreground'
                  : 'border-transparent text-muted-foreground hover:text-foreground',
              )}
            >
              {tr(tab.label)}
            </button>
          );
        })}
      </div>
      {active !== undefined ? (
        <div
          role="tabpanel"
          id={`${id}-panel-${active.key}`}
          aria-labelledby={`${id}-tab-${active.key}`}
          tabIndex={0}
          className="focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          {active.content}
        </div>
      ) : null}
    </div>
  );
}
