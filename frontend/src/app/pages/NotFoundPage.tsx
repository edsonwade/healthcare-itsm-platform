import { Link } from 'react-router';
import { EmptyState, PageHeader } from '@/components/common';
import { tr } from '@/lib/i18n';

/** Unknown URL inside the app. */
export function NotFoundPage() {
  return (
    <div className="flex flex-col gap-6 pt-3">
      <PageHeader title="Page not found" />
      <EmptyState
        title="This page does not exist"
        description="The address may be mistyped or the page may have moved."
        action={
          <Link
            to="/kanban"
            className="inline-flex h-10 items-center rounded-full bg-secondary px-5 text-sm font-medium text-secondary-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          >
            {tr('Go to the Kanban board')}
          </Link>
        }
      />
    </div>
  );
}
