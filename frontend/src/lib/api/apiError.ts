/** One invalid input of a 400 problem (backend `FieldViolation`), mapped back to form fields. */
export type FieldViolation = {
  field: string;
  message: string;
};

/**
 * Every failed API call surfaces as an ApiError, parsed from the RFC 9457 ProblemDetail the
 * backend returns (`type`, `title`, `status`, `detail`, `instance`, `traceId`, `errors[]`).
 * `status` is 0 when the request never got an HTTP answer (network failure).
 */
export class ApiError extends Error {
  readonly status: number;
  readonly title: string;
  readonly detail: string | undefined;
  readonly type: string | undefined;
  readonly instance: string | undefined;
  readonly traceId: string | undefined;
  readonly errors: readonly FieldViolation[];

  constructor(init: {
    status: number;
    title: string;
    detail?: string | undefined;
    type?: string | undefined;
    instance?: string | undefined;
    traceId?: string | undefined;
    errors?: readonly FieldViolation[] | undefined;
  }) {
    super(init.detail ?? init.title);
    this.name = 'ApiError';
    this.status = init.status;
    this.title = init.title;
    this.detail = init.detail;
    this.type = init.type;
    this.instance = init.instance;
    this.traceId = init.traceId;
    this.errors = init.errors ?? [];
  }

  /** Client errors (4xx) are not worth retrying automatically. */
  get isClientError(): boolean {
    return this.status >= 400 && this.status < 500;
  }
}

export function isApiError(value: unknown): value is ApiError {
  return value instanceof ApiError;
}

function asString(value: unknown): string | undefined {
  return typeof value === 'string' && value.length > 0 ? value : undefined;
}

function asViolations(value: unknown): FieldViolation[] {
  if (!Array.isArray(value)) return [];
  return value.flatMap((item: unknown) => {
    if (typeof item !== 'object' || item === null) return [];
    const field = asString((item as Record<string, unknown>).field);
    const message = asString((item as Record<string, unknown>).message);
    return field !== undefined && message !== undefined ? [{ field, message }] : [];
  });
}

/** Builds an ApiError from a failed response; tolerates bodies that are not ProblemDetail. */
export async function parseApiError(response: Response): Promise<ApiError> {
  let body: unknown = undefined;
  const contentType = response.headers.get('content-type') ?? '';
  if (contentType.includes('json')) {
    try {
      body = await response.json();
    } catch {
      body = undefined;
    }
  }
  const problem =
    typeof body === 'object' && body !== null ? (body as Record<string, unknown>) : {};
  const fallbackTitle = response.statusText || `HTTP ${response.status}`;
  return new ApiError({
    status: response.status,
    title: asString(problem.title) ?? fallbackTitle,
    detail: asString(problem.detail),
    type: asString(problem.type),
    instance: asString(problem.instance),
    traceId: asString(problem.traceId),
    errors: asViolations(problem.errors),
  });
}

/** The request did not reach the server or got no answer. */
export function networkError(cause: unknown): ApiError {
  const error = new ApiError({
    status: 0,
    title: 'Network error',
    detail: 'The server could not be reached. Check the connection and try again.',
  });
  if (cause instanceof Error) error.cause = cause;
  return error;
}
