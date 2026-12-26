import { KeyRound, LogOut } from 'lucide-react';
import { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { Button } from '@/components/ui/button';
import { useAuth } from '@/features/auth/authContext';
import { useT } from '@/lib/i18n';

/** Signed-in user, password change and sign-out, in the top bar. */
export function UserMenu() {
  const { state, signOut } = useAuth();
  const navigate = useNavigate();
  const [signingOut, setSigningOut] = useState(false);
  const t = useT();

  if (state.status !== 'authenticated') return null;
  const { user } = state;

  const onSignOut = async () => {
    setSigningOut(true);
    try {
      await signOut();
    } finally {
      setSigningOut(false);
      await navigate('/login', { replace: true });
    }
  };

  return (
    <div className="flex items-center gap-1">
      <span className="hidden items-center gap-3 rounded-xl border border-border py-1 pl-1 pr-4 text-sm font-medium text-foreground md:flex">
        <span
          aria-hidden="true"
          className="flex size-11 items-center justify-center rounded-lg bg-primary text-base font-semibold text-primary-foreground"
        >
          {user.displayName.charAt(0).toUpperCase()}
        </span>
        <span className="max-w-40 truncate">{user.displayName}</span>
      </span>
      <Link
        to="/change-password"
        aria-label={t('Change password')}
        title={t('Change password')}
        className="inline-flex h-8 items-center rounded-full px-3 text-foreground hover:bg-accent focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background"
      >
        <KeyRound aria-hidden="true" className="size-4" />
      </Link>
      <Button
        variant="ghost"
        size="sm"
        aria-label={t('Sign out')}
        title={t('Sign out')}
        disabled={signingOut}
        onClick={() => void onSignOut()}
      >
        <LogOut aria-hidden="true" className="size-4" />
      </Button>
    </div>
  );
}
