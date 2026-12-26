import { zodResolver } from '@hookform/resolvers/zod';
import { useMemo, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useNavigate, useSearchParams } from 'react-router';
import { Button } from '@/components/ui/button';
import { isApiError } from '@/lib/api/apiError';
import { useT } from '@/lib/i18n';
import { useAuth } from '../authContext';
import { AuthLayout } from '../components/AuthLayout';
import { FormField } from '../components/FormField';
import {
  changePasswordSchema,
  PASSWORD_MIN_LENGTH,
  safeReturnTo,
  type ChangePasswordValues,
} from '../schemas';

const FIELDS = ['currentPassword', 'newPassword'] as const;
type ServerField = (typeof FIELDS)[number];
const isServerField = (field: string): field is ServerField =>
  (FIELDS as readonly string[]).includes(field);

/**
 * Password change, also the forced first change (`pwd_change_required`). Until it succeeds the
 * backend answers 403 to everything except /auth/password, /auth/me and /auth/logout.
 */
export function ChangePasswordPage() {
  const { state, changePassword, signOut } = useAuth();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const t = useT();
  const returnTo = safeReturnTo(params.get('returnTo'));
  const [formError, setFormError] = useState<string | null>(null);

  const username = state.status === 'authenticated' ? state.user.username : '';
  const forced = state.status === 'authenticated' && state.user.passwordChangeRequired;
  const schema = useMemo(() => changePasswordSchema(username), [username]);

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<ChangePasswordValues>({
    resolver: zodResolver(schema),
    defaultValues: { currentPassword: '', newPassword: '', confirmPassword: '' },
  });

  const onSubmit = handleSubmit(async ({ currentPassword, newPassword }) => {
    setFormError(null);
    try {
      await changePassword({ currentPassword, newPassword });
      await navigate(returnTo, { replace: true });
    } catch (error) {
      if (isApiError(error)) {
        // 400: field errors from Bean Validation; 422: policy or wrong current password.
        error.errors.forEach(({ field, message }) => {
          if (isServerField(field)) setError(field, { message });
        });
        setFormError(error.detail ?? error.title);
      } else {
        setFormError('The password could not be changed. Try again.');
      }
    }
  });

  return (
    <AuthLayout title={t(forced ? 'Choose a new password' : 'Change password')}>
      {forced ? (
        <p className="mb-4 text-sm text-muted-foreground">
          {t('Your password must be changed before you can continue.')}
        </p>
      ) : null}
      <form noValidate onSubmit={(event) => void onSubmit(event)} className="flex flex-col gap-4">
        {formError !== null ? (
          <p
            role="alert"
            className="rounded-xl border border-destructive/40 px-3 py-2 text-sm text-destructive"
          >
            {formError}
          </p>
        ) : null}
        {/* Lets password managers attach the new password to the right account. */}
        <input
          type="text"
          name="username"
          autoComplete="username"
          value={username}
          readOnly
          hidden
        />
        <FormField
          label="Current password"
          type="password"
          autoComplete="current-password"
          error={errors.currentPassword?.message}
          {...register('currentPassword')}
        />
        <FormField
          label="New password"
          type="password"
          autoComplete="new-password"
          hint={`At least ${PASSWORD_MIN_LENGTH} characters, not a common password and not containing your username.`}
          error={errors.newPassword?.message}
          {...register('newPassword')}
        />
        <FormField
          label="Confirm new password"
          type="password"
          autoComplete="new-password"
          error={errors.confirmPassword?.message}
          {...register('confirmPassword')}
        />
        <Button type="submit" variant="primary" disabled={isSubmitting} className="mt-2">
          {isSubmitting ? 'Saving…' : 'Save new password'}
        </Button>
        <Button type="button" variant="ghost" onClick={() => void signOut()}>
          Sign out
        </Button>
      </form>
    </AuthLayout>
  );
}
