import { CombinedGraphQLErrors, ServerError } from '@apollo/client/errors';

/** Every code of API_CONTRACT section 5. Adding one is a contract change. */
export const serverErrorCodes = [
  'UNAUTHENTICATED',
  'INVALID_CREDENTIALS',
  'EMAIL_NOT_VERIFIED',
  'ACCOUNT_SUSPENDED',
  'FORBIDDEN',
  'NOT_FOUND',
  'VALIDATION_FAILED',
  'USERNAME_TAKEN',
  'EMAIL_TAKEN',
  'INVALID_CODE',
  'CODE_EXPIRED',
  'TOO_MANY_ATTEMPTS',
  'RATE_LIMITED',
  'LOCATION_REQUIRED',
  'LOCATION_INACCURATE',
  'TOO_FAR_FROM_PLACE',
  'PLACE_NOT_FOUND',
  'MEDIA_INVALID',
  'MEDIA_TOO_LARGE',
  'NOT_IMPLEMENTED',
  'INTERNAL_ERROR',
] as const;

export type ServerErrorCode = (typeof serverErrorCodes)[number];

/** Codes the client itself produces when no server code exists. */
export const clientErrorCodes = ['NETWORK_ERROR', 'UNKNOWN'] as const;

export type ClientErrorCode = (typeof clientErrorCodes)[number];

/** A known code, or any string the server may add before the app learns about it. */
export type ErrorCode = ServerErrorCode | ClientErrorCode | (string & {});

const knownCodes: ReadonlySet<string> = new Set<string>([...serverErrorCodes, ...clientErrorCodes]);

export function isKnownErrorCode(code: string): boolean {
  return knownCodes.has(code);
}

/** Codes for which repeating the same request unchanged can succeed. */
const retryableCodes: ReadonlySet<string> = new Set([
  'NETWORK_ERROR',
  'INTERNAL_ERROR',
  'RATE_LIMITED',
  'LOCATION_INACCURATE',
]);

/** The one error shape the rest of the app handles. Raw server text is never kept in it. */
export class AppError extends Error {
  readonly code: ErrorCode;
  readonly details: Readonly<Record<string, unknown>>;
  readonly retryable: boolean;

  constructor(code: ErrorCode, details: Record<string, unknown> = {}, retryable?: boolean) {
    super(code);
    this.name = 'AppError';
    this.code = code;
    this.details = details;
    this.retryable = retryable ?? retryableCodes.has(code);
  }
}

export function isAppError(value: unknown): value is AppError {
  return value instanceof AppError;
}

type RawGraphQLError = { extensions?: Record<string, unknown> | null };

function fromExtensions(extensions: Record<string, unknown> | null | undefined): AppError {
  const { code, ...details } = extensions ?? {};
  if (typeof code === 'string' && code.length > 0) return new AppError(code, details);
  // A server error without a code is treated as an unexpected failure.
  return new AppError('UNKNOWN', details, false);
}

function fromStatus(status: number): AppError {
  if (status === 401) return new AppError('UNAUTHENTICATED');
  if (status === 403) return new AppError('FORBIDDEN');
  if (status === 404) return new AppError('NOT_FOUND');
  if (status === 413) return new AppError('MEDIA_TOO_LARGE');
  if (status === 429) return new AppError('RATE_LIMITED');
  if (status >= 500) return new AppError('INTERNAL_ERROR');
  return new AppError('UNKNOWN', { status }, false);
}

/** Reads the `{ code, ...details }` JSON body REST endpoints return (API_CONTRACT section 5). */
function fromRestBody(bodyText: string, status: number): AppError {
  try {
    const parsed: unknown = JSON.parse(bodyText);
    if (parsed && typeof parsed === 'object' && 'code' in parsed) {
      return fromExtensions(parsed as Record<string, unknown>);
    }
  } catch {
    // Not JSON: fall through to the status mapping.
  }
  return fromStatus(status);
}

/** Turns any failure (GraphQL, network, HTTP, unknown) into an `AppError`. */
export function normalizeError(error: unknown): AppError {
  if (error instanceof AppError) return error;
  if (CombinedGraphQLErrors.is(error)) {
    const errors = error.errors as readonly RawGraphQLError[];
    // Prefer the first error that carries a code.
    const coded = errors.find((e) => typeof e.extensions?.code === 'string');
    return fromExtensions((coded ?? errors[0])?.extensions);
  }
  if (ServerError.is(error)) return fromRestBody(error.bodyText, error.statusCode);
  // fetch rejects with a TypeError when the request never reached the server.
  if (error instanceof TypeError || (error instanceof Error && /network/i.test(error.message))) {
    return new AppError('NETWORK_ERROR');
  }
  return new AppError('UNKNOWN', {}, false);
}

/** Builds an `AppError` from a failed REST response (non-2xx), reading its JSON body. */
export async function errorFromResponse(response: Response): Promise<AppError> {
  const bodyText = await response.text().catch(() => '');
  return fromRestBody(bodyText, response.status);
}

/** True when a raw GraphQL `errors` array carries UNAUTHENTICATED. */
export function hasUnauthenticatedError(
  errors: readonly RawGraphQLError[] | undefined | null,
): boolean {
  return !!errors?.some((e) => e.extensions?.code === 'UNAUTHENTICATED');
}
