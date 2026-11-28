import { CombinedGraphQLErrors, ServerError } from '@apollo/client/errors';

import { i18n, initI18n } from '@/lib/i18n';

import { errorMessage } from './error-messages';
import { AppError, normalizeError, serverErrorCodes } from './errors';

initI18n('en');

function graphQLFailure(extensions?: Record<string, unknown>) {
  return new CombinedGraphQLErrors({
    data: null,
    errors: [{ message: 'raw server text', extensions }],
  });
}

describe('normalizeError', () => {
  it('reads the code and details from a GraphQL error', () => {
    const error = normalizeError(graphQLFailure({ code: 'RATE_LIMITED', retryAfterSeconds: 12 }));
    expect(error).toBeInstanceOf(AppError);
    expect(error.code).toBe('RATE_LIMITED');
    expect(error.details).toEqual({ retryAfterSeconds: 12 });
    expect(error.retryable).toBe(true);
  });

  it('keeps an unknown code but marks it for the fallback message', () => {
    const error = normalizeError(graphQLFailure({ code: 'BRAND_NEW_CODE' }));
    expect(error.code).toBe('BRAND_NEW_CODE');
  });

  it('treats a server error without a code as UNKNOWN and not retryable', () => {
    const error = normalizeError(graphQLFailure());
    expect(error.code).toBe('UNKNOWN');
    expect(error.retryable).toBe(false);
  });

  it('maps a network failure to a retryable NETWORK_ERROR', () => {
    const error = normalizeError(new TypeError('Network request failed'));
    expect(error.code).toBe('NETWORK_ERROR');
    expect(error.retryable).toBe(true);
  });

  it('maps HTTP failures: 401 and 5xx', () => {
    const http = (status: number, body = '') =>
      new ServerError('x', { response: new Response(body, { status }), bodyText: body });
    expect(normalizeError(http(401)).code).toBe('UNAUTHENTICATED');
    expect(normalizeError(http(503)).code).toBe('INTERNAL_ERROR');
    expect(normalizeError(http(400, '{"code":"MEDIA_INVALID"}')).code).toBe('MEDIA_INVALID');
  });

  it('maps anything else to UNKNOWN', () => {
    expect(normalizeError('boom').code).toBe('UNKNOWN');
    expect(normalizeError(undefined).code).toBe('UNKNOWN');
  });

  it('returns an AppError unchanged', () => {
    const original = new AppError('FORBIDDEN');
    expect(normalizeError(original)).toBe(original);
  });
});

describe('errorMessage', () => {
  const t = (lng: 'tr' | 'en') => (key: string, options?: Record<string, unknown>) =>
    i18n.t(key, { ...options, lng }) as string;

  it.each(['tr', 'en'] as const)('has a %s message for every API_CONTRACT code', (lang) => {
    for (const code of serverErrorCodes) {
      const message = errorMessage(new AppError(code), t(lang), lang);
      expect(message).not.toBe(`errors.${code}`);
      expect(message.length).toBeGreaterThan(5);
      // Plain codes must not leak into the user-facing text.
      expect(message).not.toContain(code);
    }
  });

  it.each(['tr', 'en'] as const)('has client-code and fallback messages in %s', (lang) => {
    expect(errorMessage(new AppError('NETWORK_ERROR'), t(lang), lang)).not.toMatch(/^errors\./);
    expect(errorMessage(new AppError('UNKNOWN'), t(lang), lang)).not.toMatch(/^errors\./);
  });

  it('uses the fallback for an unknown code and never shows raw server text', () => {
    const failure = graphQLFailure({ code: 'BRAND_NEW_CODE' });
    expect(errorMessage(failure, t('en'), 'en')).toBe(i18n.t('errors.fallback', { lng: 'en' }));
    expect(errorMessage(failure, t('tr'), 'tr')).toBe(i18n.t('errors.fallback', { lng: 'tr' }));
    expect(errorMessage(failure, t('en'), 'en')).not.toContain('raw server text');
  });

  it('uses details: wait time, distances and size limit, in each language', () => {
    expect(
      errorMessage(new AppError('RATE_LIMITED', { retryAfterSeconds: 30 }), t('en'), 'en'),
    ).toContain('30 seconds');
    expect(
      errorMessage(new AppError('RATE_LIMITED', { retryAfterSeconds: 1 }), t('en'), 'en'),
    ).toContain('1 second.');
    expect(
      errorMessage(
        new AppError('TOO_FAR_FROM_PLACE', { distanceMeters: 1250, allowedMeters: 200 }),
        t('tr'),
        'tr',
      ),
    ).toContain('1,3 km');
    expect(
      errorMessage(
        new AppError('TOO_FAR_FROM_PLACE', { distanceMeters: 1250, allowedMeters: 200 }),
        t('en'),
        'en',
      ),
    ).toContain('200 m');
    expect(
      errorMessage(new AppError('MEDIA_TOO_LARGE', { maxBytes: 5 * 1024 * 1024 }), t('tr'), 'tr'),
    ).toContain('5,0 MB');
    expect(
      errorMessage(new AppError('LOCATION_INACCURATE', { maxAccuracyMeters: 50 }), t('en'), 'en'),
    ).toContain('50 m');
  });

  it('falls back to the plain message when details are missing', () => {
    expect(errorMessage(new AppError('TOO_FAR_FROM_PLACE'), t('en'), 'en')).toBe(
      i18n.t('errors.TOO_FAR_FROM_PLACE', { lng: 'en' }),
    );
  });
});
