import { Construction } from 'lucide-react';
import { useMatches } from 'react-router';
import { EmptyState, PageHeader } from '@/components/common';

export type RouteHandle = { title: string };

function isRouteHandle(value: unknown): value is RouteHandle {
  return (
    typeof value === 'object' &&
    value !== null &&
    typeof (value as Record<string, unknown>).title === 'string'
  );
}

/**
 * Stand-in for feature pages that later tasks build (each route is lazy-loaded, so replacing
 * the import is all a feature task needs). The title comes from the route `handle`.
 */
export function PlaceholderPage() {
  const handle = useMatches()
    .map((match) => match.handle)
    .filter(isRouteHandle)
    .at(-1);
  const title = handle?.title ?? 'Command Center';
  return (
    <div className="flex flex-col gap-6 pt-3">
      <PageHeader title={title} />
      <EmptyState
        icon={Construction}
        title="Not available yet"
        description={`The ${title} screen is part of a later delivery.`}
      />
    </div>
  );
}
