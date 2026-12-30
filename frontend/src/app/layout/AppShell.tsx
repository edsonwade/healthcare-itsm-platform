import { Menu, Plus, Search, Ticket } from 'lucide-react';
import { Fragment, useId, useState, type FormEvent } from 'react';
import { Link, Outlet, useLocation, useNavigate } from 'react-router';
import { Button } from '@/components/ui/button';
import { NotificationCenter } from '@/features/notifications';
import { useLanguage, useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { ThemeToggle } from '@/app/theme/ThemeToggle';
import { LanguageToggle } from './LanguageToggle';
import { NAV_ITEMS, QUICK_REGISTER_PATH, sectionOf } from './navigation';
import { useQuickRegisterShortcut } from './useQuickRegisterShortcut';
import { UserMenu } from './UserMenu';

const focusRing =
  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background';

/**
 * App shell (ADR-020): full-height sidebar, top bar (global search, Quick register, settings,
 * theme toggle, user menu) and the routed page.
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
  const t = useT();
  const language = useLanguage();
  const { pathname } = useLocation();
  const section = sectionOf(pathname);
  // Tabs only on the views themselves, not on a single ticket or a form.
  const tabs = section?.tabs?.some((tab) => tab.to === pathname) ? section.tabs : undefined;

  const onSearch = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const query = new FormData(event.currentTarget).get('q');
    const text = typeof query === 'string' ? query.trim() : '';
    void navigate(text === '' ? '/search' : `/search?q=${encodeURIComponent(text)}`);
  };

  return (
    <div className="app-scene flex min-h-screen">
      <a
        href="#main-content"
        className={cn(
          'sr-only z-50 rounded-lg bg-secondary px-4 py-2 text-secondary-foreground focus:not-sr-only focus:fixed focus:left-4 focus:top-4',
          focusRing,
        )}
      >
        {t('Skip to main content')}
      </a>

      <nav
        id={navId}
        aria-label={t('Main')}
        hidden={!sidebarOpen}
        className={cn(
          'm-3 shrink-0 flex-col self-start rounded-xl border border-foreground/8 bg-card/70 py-4 backdrop-blur-md shadow-[0_8px_30px_rgb(var(--shadow)/var(--shadow-alpha))] md:sticky md:top-3 md:min-h-[calc(100vh-1.5rem)]',
          sidebarOpen ? 'flex w-48 xl:w-56' : 'hidden',
        )}
      >
        <Link
          to="/kanban"
          className={cn(
            'mx-4 mb-6 flex items-center gap-2.5 rounded-md text-base font-bold leading-tight',
            focusRing,
          )}
        >
          <span
            aria-hidden="true"
            className="flex size-8 shrink-0 -rotate-12 items-center justify-center rounded-lg bg-primary text-primary-foreground"
          >
            <Ticket className="size-4" />
          </span>
          Command Center
        </Link>
        <ul className="flex flex-col gap-1 px-2">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = item === section;
            return (
              <li key={item.to}>
                <Link
                  to={item.to}
                  {...(active ? { 'aria-current': 'page' as const } : {})}
                  className={cn(
                    'flex items-center gap-3 rounded-xl px-3 py-2 text-sm transition-colors duration-150',
                    active
                      ? 'bg-primary font-semibold text-primary-foreground shadow-md'
                      : 'font-medium text-muted-foreground hover:bg-accent hover:text-accent-foreground',
                    focusRing,
                  )}
                >
                  <Icon aria-hidden="true" className="size-4 shrink-0" />
                  {t(item.label)}
                </Link>
              </li>
            );
          })}
        </ul>
      </nav>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex flex-wrap items-center gap-2 px-4 py-3 xl:px-6">
          <Button
            variant="ghost"
            aria-label={t(sidebarOpen ? 'Hide navigation' : 'Show navigation')}
            aria-expanded={sidebarOpen}
            aria-controls={navId}
            onClick={() => setSidebarOpen((open) => !open)}
            className="px-2"
          >
            <Menu aria-hidden="true" className="size-6" />
          </Button>

          <form
            role="search"
            onSubmit={onSearch}
            className="order-last flex min-w-0 basis-full justify-end md:order-none md:ml-auto md:flex-1 md:basis-0"
          >
            <label htmlFor={searchId} className="sr-only">
              {t('Search tickets')}
            </label>
            <div className="relative w-full max-w-md">
              <input
                id={searchId}
                name="q"
                type="search"
                placeholder={t('Search here')}
                className={cn(
                  'h-10 w-full rounded-full border border-foreground/8 bg-card/60 pl-4 pr-10 text-sm text-foreground placeholder:text-muted-foreground backdrop-blur-sm',
                  focusRing,
                )}
              />
              <Search
                aria-hidden="true"
                className="pointer-events-none absolute right-4 top-1/2 size-4 -translate-y-1/2 text-muted-foreground"
              />
            </div>
          </form>

          <Button
            variant="primary"
            aria-keyshortcuts="N"
            onClick={() => void navigate(QUICK_REGISTER_PATH)}
            className="rounded-full"
          >
            <Plus aria-hidden="true" className="size-4" />
            {t('Quick register')}
          </Button>
          <NotificationCenter />
          <LanguageToggle />
          <ThemeToggle />
          <UserMenu />
        </header>

        <main
          id="main-content"
          tabIndex={-1}
          className="min-w-0 flex-1 px-4 pb-6 outline-none xl:px-6"
        >
          {tabs ? (
            <nav aria-label={t('Section')} className="mb-4">
              <ul className="flex flex-wrap gap-2">
                {tabs.map((tab) => (
                  <li key={tab.to}>
                    <Link
                      to={tab.to}
                      {...(tab.to === pathname ? { 'aria-current': 'page' as const } : {})}
                      className={cn(
                        'inline-flex rounded-full border px-4 py-1.5 text-sm font-medium',
                        tab.to === pathname
                          ? 'border-primary bg-primary text-primary-foreground'
                          : 'border-border text-muted-foreground hover:bg-accent hover:text-accent-foreground',
                        focusRing,
                      )}
                    >
                      {t(tab.label)}
                    </Link>
                  </li>
                ))}
              </ul>
            </nav>
          ) : null}
          {/* Mounted again on a language change, so every screen text is translated anew. */}
          <Fragment key={language}>
            <Outlet />
          </Fragment>
        </main>
      </div>
    </div>
  );
}
