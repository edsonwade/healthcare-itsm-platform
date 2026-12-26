import { BarChart3, BookOpen, FileUp, ListChecks, Settings, type LucideIcon } from 'lucide-react';

export type SectionTab = { to: string; label: string };

export type NavItem = {
  to: string;
  label: string;
  icon: LucideIcon;
  /** Views of the same subject, shown as tabs above the page. */
  tabs?: readonly SectionTab[];
};

/**
 * The five sidebar entries (ADR-020). Kanban, still the home screen, is a view of Tickets; the
 * search page is reached from the search box in the top bar.
 */
export const NAV_ITEMS: readonly NavItem[] = [
  {
    to: '/tickets',
    label: 'Tickets',
    icon: ListChecks,
    tabs: [
      { to: '/tickets', label: 'List' },
      { to: '/kanban', label: 'Kanban' },
      { to: '/tickets/reopened', label: 'Reopened' },
    ],
  },
  { to: '/knowledge', label: 'Knowledge', icon: BookOpen },
  {
    to: '/dashboard',
    label: 'Reports',
    icon: BarChart3,
    tabs: [
      { to: '/dashboard', label: 'Dashboard' },
      { to: '/analytics', label: 'Analytics' },
    ],
  },
  { to: '/import', label: 'Import', icon: FileUp },
  { to: '/settings', label: 'Settings', icon: Settings },
];

const under = (pathname: string, base: string) =>
  pathname === base || pathname.startsWith(`${base}/`);

/** The sidebar entry a page belongs to. */
export function sectionOf(pathname: string): NavItem | undefined {
  return NAV_ITEMS.find(
    (item) =>
      under(pathname, item.to) || (item.tabs?.some((tab) => under(pathname, tab.to)) ?? false),
  );
}

/** Global shortcut that opens ticket registration ("Quick register", enterprise-ui-ux skill). */
export const QUICK_REGISTER_KEY = 'n';
export const QUICK_REGISTER_PATH = '/tickets/new';
