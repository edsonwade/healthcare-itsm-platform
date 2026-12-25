import {
  BarChart3,
  BookOpen,
  Columns3,
  FileUp,
  LayoutDashboard,
  ListChecks,
  RotateCcw,
  Search,
  Settings,
  type LucideIcon,
} from 'lucide-react';

export type NavItem = {
  to: string;
  label: string;
  icon: LucideIcon;
};

/** Sidebar entries (FRONTEND_ARCHITECTURE.md 3). Kanban is the home screen. */
export const NAV_ITEMS: readonly NavItem[] = [
  { to: '/kanban', label: 'Kanban', icon: Columns3 },
  { to: '/dashboard', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/tickets', label: 'Tickets', icon: ListChecks },
  { to: '/tickets/reopened', label: 'Reopened', icon: RotateCcw },
  { to: '/knowledge', label: 'Knowledge base', icon: BookOpen },
  { to: '/search', label: 'Search', icon: Search },
  { to: '/analytics', label: 'Analytics', icon: BarChart3 },
  { to: '/import', label: 'Import / export', icon: FileUp },
  { to: '/settings', label: 'Settings', icon: Settings },
];

/** Global shortcut that opens ticket registration ("Quick register", enterprise-ui-ux skill). */
export const QUICK_REGISTER_KEY = 'n';
export const QUICK_REGISTER_PATH = '/tickets/new';
