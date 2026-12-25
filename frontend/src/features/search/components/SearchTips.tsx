import type { ReactNode } from 'react';
import { wantedTerms } from '../highlight';
import type { SearchFilters } from '../types';

function TipList({ label, children }: { label: string; children: ReactNode }) {
  return (
    <ul
      aria-label={label}
      className="flex max-w-md list-disc flex-col gap-1.5 pl-5 text-left text-sm text-muted-foreground"
    >
      {children}
    </ul>
  );
}

function Example({ children }: { children: string }) {
  return <code className="font-mono text-foreground">{children}</code>;
}

/** How to search, shown before the first search. */
export function SearchSyntaxTips() {
  return (
    <TipList label="Search tips">
      <li>
        <Example>vpn timeout</Example> finds records with both words, whole and in any order.
      </li>
      <li>
        <Example>&quot;rekey timer&quot;</Example> finds the words together, as a phrase.
      </li>
      <li>
        <Example>printer or scanner</Example> finds either of them.
      </li>
      <li>
        <Example>vpn -wifi</Example> leaves out records with the second word.
      </li>
    </TipList>
  );
}

/** Why this search may have found nothing, the likeliest reason first. */
export function NoResultsTips({ filters }: { filters: SearchFilters }) {
  if (wantedTerms(filters.q).length === 0) {
    return (
      <TipList label="Search tips">
        <li>Type at least one word to look for, not only words to leave out.</li>
      </TipList>
    );
  }
  const ticketsOnly = filters.statuses.length > 0 || filters.priorities.length > 0;
  return (
    <TipList label="Search tips">
      {ticketsOnly ? (
        <li>Articles have no ticket status or priority: those filters leave them out.</li>
      ) : null}
      {filters.q.includes('"') ? <li>Remove the quotes, to find the words in any order.</li> : null}
      <li>Use fewer words: all of them must be in the same record.</li>
      <li>
        Write whole words, and try other forms: <Example>print</Example> does not find{' '}
        <Example>printer</Example>.
      </li>
      <li>
        Put <Example>or</Example> between alternatives: <Example>printer or scanner</Example>.
      </li>
      {!filters.includeArchived ? (
        <li>Include archived: archived tickets and articles are hidden.</li>
      ) : null}
    </TipList>
  );
}
