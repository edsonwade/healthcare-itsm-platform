import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Navigate, useNavigate, useSearchParams } from 'react-router';
import { Button } from '@/components/ui/button';
import { isApiError } from '@/lib/api/apiError';
import { LanguageToggle } from '@/app/layout/LanguageToggle';
import { useT } from '@/lib/i18n';
import { useAuth } from '../authContext';
import { AuthLayout } from '../components/AuthLayout';
import { FormField } from '../components/FormField';
import { CHANGE_PASSWORD_PATH } from '../components/RequireAuth';
import { loginSchema, safeReturnTo, type LoginValues } from '../schemas';

function signInErrorMessage(error: unknown): string {
  if (isApiError(error)) {
    // The backend answers every credential problem (unknown user, wrong password, locked
    // account) with the same 401, so the message must not say which one it was.
    if (error.status === 401) {
      return 'Sign-in failed. Check your username and password. After 5 failed attempts the account is locked for 15 minutes.';
    }
    if (error.status === 0) return error.detail ?? 'The server could not be reached.';
    return error.detail ?? error.title;
  }
  return 'Sign-in failed. Try again.';
}

/** Sign-in page (ADR-019): on success goes to `returnTo`, or to the forced password change. */
export function LoginPage() {
  const { state, signIn } = useAuth();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const returnTo = safeReturnTo(params.get('returnTo'));
  const [formError, setFormError] = useState<string | null>(null);
  const t = useT();

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<LoginValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { username: '', password: '' },
  });

  if (state.status === 'authenticated' && !isSubmitting) {
    const target = state.user.passwordChangeRequired
      ? `${CHANGE_PASSWORD_PATH}?returnTo=${encodeURIComponent(returnTo)}`
      : returnTo;
    return <Navigate to={target} replace />;
  }

  const onSubmit = handleSubmit(async (values) => {
    setFormError(null);
    try {
      const user = await signIn(values);
      await navigate(
        user.passwordChangeRequired
          ? `${CHANGE_PASSWORD_PATH}?returnTo=${encodeURIComponent(returnTo)}`
          : returnTo,
        { replace: true },
      );
    } catch (error) {
      setFormError(signInErrorMessage(error));
    }
  });

  return (
    <AuthLayout title={t('Sign in')}>
      <form noValidate onSubmit={(event) => void onSubmit(event)} className="flex flex-col gap-4">
        {formError !== null ? (
          <p
            role="alert"
            className="rounded-xl border border-destructive/40 px-3 py-2 text-sm text-destructive"
          >
            {t(formError)}
          </p>
        ) : null}
        <FormField
          label={t('Username')}
          autoComplete="username"
          autoCapitalize="none"
          spellCheck={false}
          error={errors.username?.message}
          {...register('username')}
        />
        <FormField
          label={t('Password')}
          type="password"
          autoComplete="current-password"
          error={errors.password?.message}
          {...register('password')}
        />
        <Button type="submit" variant="primary" disabled={isSubmitting} className="mt-2">
          {t(isSubmitting ? 'Signing in…' : 'Sign in')}
        </Button>
        <div className="flex justify-center">
          <LanguageToggle />
        </div>
      </form>
    </AuthLayout>
  );
}
