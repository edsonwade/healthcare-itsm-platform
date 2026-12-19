import { Menu, Plus, Search } from 'lucide-react';
import { useId, useState, type FormEvent } from 'react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router';
import { Button } from '@/components/ui/button';
import { cn } from '@/lib/utils';
import { ThemeToggle } from '@/app/theme/ThemeToggle';
import { NAV_ITEMS, QUICK_REGISTER_PATH } from './navigation';
import { useQuickRegisterShortcut } from './useQuickRegisterShortcut';
import { UserMenu } from './UserMenu';

const focusRing =
  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background';

/**
 * App shell: collapsible sidebar navigation, top bar (global search, Quick register, theme
 * toggle, user menu) and the routed page.
 */
export function AppShell() {
  // Collapsed by default below 768 px (FRONTEND_ARCHITECTURE.md 9).
  const [sidebarOpen, setSidebarOpen] = useState(
    () =>
      typeof window.matchMedia !== 'function' || window.matchMedia('(min-width: 768px)').matches,
  );
  const navId = useId();
  const searchId = useId();
  const navigate = useNavigate();
  useQuickRegisterShortcut();

  const onSearch = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const query = new FormData(event.currentTarget).get('q');
    const text = typeof query === 'string' ? query.trim() : '';
    void navigate(text === '' ? '/search' : `/search?q=${encodeURIComponent(text)}`);
  };

  return (
    <div className="flex min-h-screen">
      <a
        href="#main-content"
        className={cn(
          'sr-only z-50 rounded-full bg-secondary px-4 py-2 text-secondary-foreground focus:not-sr-only focus:fixed focus:left-4 focus:top-4',
          focusRing,
        )}
      >
        Skip to main content
      </a>

      <nav
        id={navId}
        aria-label="Main"
        hidden={!sidebarOpen}
        className={cn(
          'glass-panel m-3 mr-0 shrink-0 flex-col gap-1 p-3',
          sidebarOpen ? 'flex w-56' : 'hidden',
        )}
      >
        <Link
          to="/kanban"
          className={cn('mb-4 rounded-md px-2 font-display text-lg font-light', focusRing)}
        >
          Command Center
        </Link>
        <ul className="flex flex-col gap-1">
          {NAV_ITEMS.map(({ to, label, icon: Icon }) => (
            <li key={to}>
              <NavLink
                to={to}
                className={({ isActive }) =>
                  cn(
                    'flex items-center gap-3 rounded-lg px-3 py-2 text-sm transition-colors duration-150',
                    isActive
                      ? 'bg-secondary font-medium text-secondary-foreground'
                      : 'text-muted-foreground hover:bg-accent hover:text-accent-foreground',
                    focusRing,
                  )
                }
              >
                <Icon aria-hidden="true" className="size-4 shrink-0" />
                {label}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="glass-panel m-3 flex items-center gap-3 px-3 py-2">
          <Button
            variant="ghost"
            size="sm"
            aria-label={sidebarOpen ? 'Hide navigation' : 'Show navigation'}
            aria-expanded={sidebarOpen}
            aria-controls={navId}
            onClick={() => setSidebarOpen((open) => !open)}
          >
            <Menu aria-hidden="true" className="size-4" />
          </Button>

          <form role="search" onSubmit={onSearch} className="flex min-w-0 flex-1 items-center">
            <label htmlFor={searchId} className="sr-only">
              Search tickets
            </label>
            <div className="relative w-full max-w-md">
              <Search
                aria-hidden="true"
                className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground"
              />
              <input
                id={searchId}
                name="q"
                type="search"
                placeholder="Search tickets…"
                className={cn(
                  'h-9 w-full rounded-full border border-input bg-card pl-9 pr-3 text-sm text-foreground placeholder:text-muted-foreground',
                  focusRing,
                )}
              />
            </div>
          </form>

          <Button
            variant="primary"
            size="sm"
            aria-keyshortcuts="N"
            onClick={() => void navigate(QUICK_REGISTER_PATH)}
          >
            <Plus aria-hidden="true" className="size-4" />
            Quick register
          </Button>
          <ThemeToggle />
          <UserMenu />
        </header>

        <main id="main-content" tabIndex={-1} className="min-w-0 flex-1 px-3 pb-6 outline-none">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
