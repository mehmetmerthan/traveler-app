/**
 * The only module that reads environment variables for the app (EXPO_PUBLIC_* values are
 * inlined at build time). Everything else imports from here.
 */
export const DEFAULT_API_URL = 'http://127.0.0.1:58080';

/** Normalizes a configured base URL: falls back to the default and drops trailing slashes. */
export function resolveApiUrl(raw: string | undefined): string {
  return (raw || DEFAULT_API_URL).replace(/\/+$/, '');
}

export const apiUrl: string = resolveApiUrl(process.env.EXPO_PUBLIC_API_URL);

export const graphqlUrl: string = `${apiUrl}/graphql`;
