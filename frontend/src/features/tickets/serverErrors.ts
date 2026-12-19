import { isApiError } from '@/lib/api/apiError';

/*
 * Maps a failed save onto the form (acceptance criterion "server validation errors mapped to
 * fields"). The backend answers:
 * - 400 with `errors[]` {field, message} from Bean Validation: each known field gets its message;
 *   nested names such as `tagIds[0]` map to their root field;
 * - 409 when the EasyVista reference is already registered (register) or the ticket changed since
 *   it was read / is archived (update);
 * - 422 for an invalid classification or an unknown tag.
 * The ProblemDetail `detail` is always shown as the form message, so nothing is hidden.
 */

export type MappedServerError<F extends string> = {
  /** Field → message, only for fields the form has. */
  fieldErrors: Partial<Record<F, string>>;
  /** Message for the form-level alert. */
  formError: string;
  /** 409 on an update: the ticket must be reloaded before saving again. */
  stale: boolean;
};

const rootField = (field: string): string => field.split(/[.[]/, 1)[0] ?? field;

export function mapServerError<F extends string>(
  error: unknown,
  fields: readonly F[],
  mode: 'register' | 'update',
): MappedServerError<F> {
  if (!isApiError(error)) {
    return {
      fieldErrors: {},
      formError: 'The ticket could not be saved. Try again.',
      stale: false,
    };
  }
  const known = (field: string): field is F => (fields as readonly string[]).includes(field);
  const fieldErrors: Partial<Record<F, string>> = {};
  /** First message wins; fields the form does not have are ignored. */
  const put = (field: string, message: string) => {
    if (known(field) && fieldErrors[field] === undefined) fieldErrors[field] = message;
  };
  error.errors.forEach(({ field, message }) => put(rootField(field), message));

  const detail = error.detail ?? error.title;
  if (error.status === 409 && mode === 'register') put('easyVistaReference', detail);
  if (error.status === 422) {
    const lower = detail.toLowerCase();
    if (lower.includes('tag')) put('tagIds', detail);
    else if (lower.includes('subcategor')) put('subcategoryId', detail);
    else if (lower.includes('categor')) put('categoryId', detail);
  }

  const stale = error.status === 409 && mode === 'update';
  const formError =
    error.status === 400 && Object.keys(fieldErrors).length > 0
      ? 'Some fields need attention.'
      : detail;
  return { fieldErrors, formError, stale };
}
