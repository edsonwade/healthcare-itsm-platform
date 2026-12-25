import { BADGE_BASE } from '@/components/common/statusMeta';
import { cn } from '@/lib/utils';
import { ARTICLE_STATUS_META } from '../statusMeta';
import type { ArticleStatus } from '../types';

export function ArticleStatusBadge({ status }: { status: ArticleStatus }) {
  const { label, icon: Icon, className } = ARTICLE_STATUS_META[status];
  return (
    <span className={cn(BADGE_BASE, className)} data-status={status}>
      <Icon aria-hidden="true" className="size-3.5 shrink-0" />
      <span>{label}</span>
    </span>
  );
}
