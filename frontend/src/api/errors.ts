import type { components } from './schema';

type ErrorResponse = components['schemas']['ErrorResponse'];
type DeckIssue = components['schemas']['DeckIssue'];

export interface ApiErrorInit {
  code: string;
  status: number;
  message?: string;
  validationErrors?: ErrorResponse['validationErrors'];
  issues?: DeckIssue[];
  retryAfterSeconds?: number;
}

/**
 * Normalised API failure. Always branch on `code`, never on the server `message`
 * (it is not translated and may change).
 */
export class ApiError extends Error {
  readonly code: string;
  readonly status: number;
  readonly validationErrors: NonNullable<ErrorResponse['validationErrors']>;
  readonly issues: DeckIssue[];
  readonly retryAfterSeconds?: number;

  constructor(init: ApiErrorInit) {
    super(init.message ?? init.code);
    this.name = 'ApiError';
    this.code = init.code;
    this.status = init.status;
    this.validationErrors = init.validationErrors ?? [];
    this.issues = init.issues ?? [];
    this.retryAfterSeconds = init.retryAfterSeconds;
  }
}

export function isApiError(value: unknown): value is ApiError {
  return value instanceof ApiError;
}

/** Backend returns 400 INVALID_PARAMETER when validation filters exceed 1000 visible decks. */
export function isDeckValidationFilterLimit(error: unknown): boolean {
  return isApiError(error) && error.status === 400 && error.code === 'INVALID_PARAMETER';
}

function parseRetryAfter(response: Response): number | undefined {
  const raw = response.headers.get('Retry-After');
  if (!raw) return undefined;
  const seconds = Number(raw);
  return Number.isFinite(seconds) && seconds >= 0 ? seconds : undefined;
}

export function toApiError(error: unknown, response: Response): ApiError {
  if (isApiError(error)) return error;

  const body = (error ?? {}) as ErrorResponse;
  const code =
    typeof body.error === 'string' && body.error.length > 0
      ? body.error
      : response.status === 0
        ? 'NETWORK_ERROR'
        : 'UNKNOWN';

  return new ApiError({
    code,
    status: response.status,
    message: typeof body.message === 'string' ? body.message : undefined,
    validationErrors: body.validationErrors,
    issues: body.issues,
    retryAfterSeconds: parseRetryAfter(response),
  });
}

/** Field-level messages from a 400, keyed by DTO field name. */
export function validationMessagesByField(error: ApiError): Record<string, string[]> {
  const map: Record<string, string[]> = {};
  for (const item of error.validationErrors) {
    if (!item.field) continue;
    const key = item.field.split('.').pop() ?? item.field;
    map[key] = [...(map[key] ?? []), item.message ?? error.code];
  }
  return map;
}
