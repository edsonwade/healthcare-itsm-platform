import { KeyRound, LogOut } from 'lucide-react';
import { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { Button } from '@/components/ui/button';
import { useAuth } from '@/features/auth/authContext';

/** Signed-in user, password change and sign-out, in the top bar. */
export function UserMenu() {
  const { state, signOut } = useAuth();
  const navigate = useNavigate();
  const [signingOut, setSigningOut] = useState(false);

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
      <span className="hidden max-w-40 truncate px-2 text-sm text-muted-foreground md:inline">
        {user.displayName}
      </span>
      <Link
        to="/change-password"
        aria-label="Change password"
        title="Change password"
        className="inline-flex h-8 items-center rounded-full px-3 text-foreground hover:bg-accent focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background"
      >
        <KeyRound aria-hidden="true" className="size-4" />
      </Link>
      <Button
        variant="ghost"
        size="sm"
        aria-label="Sign out"
        title="Sign out"
        disabled={signingOut}
        onClick={() => void onSignOut()}
      >
        <LogOut aria-hidden="true" className="size-4" />
      </Button>
    </div>
  );
}
