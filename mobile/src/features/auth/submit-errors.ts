import { normalizeError } from '@/lib/api';

export type MappedSubmitError = {
  /** Field name to i18n key of the message shown on that field. */
  fields: Record<string, string>;
  /** True when nothing could be placed on a field and the whole error belongs in the form banner. */
  banner: boolean;
};

/**
 * Decides where a failed submit is reported: `USERNAME_TAKEN` and `EMAIL_TAKEN` on their fields,
 * the entries of `VALIDATION_FAILED.fields` on the fields the form has, everything else in the
 * form banner (through `useErrorMessage`, never raw server text).
 */
export function mapSubmitError(error: unknown, formFields: readonly string[]): MappedSubmitError {
  const { code, details } = normalizeError(error);
  const has = (name: string) => formFields.includes(name);

  if (code === 'USERNAME_TAKEN' && has('username')) {
    return { fields: { username: 'errors.USERNAME_TAKEN' }, banner: false };
  }
  if (code === 'EMAIL_TAKEN' && has('email')) {
    return { fields: { email: 'errors.EMAIL_TAKEN' }, banner: false };
  }
  if (code === 'INVALID_CODE' && has('code')) {
    return { fields: { code: 'errors.INVALID_CODE' }, banner: false };
  }
  if (code === 'VALIDATION_FAILED' && Array.isArray(details.fields)) {
    const fields: Record<string, string> = {};
    for (const entry of details.fields as unknown[]) {
      const field =
        entry && typeof entry === 'object' ? (entry as { field?: unknown }).field : undefined;
      if (typeof field === 'string' && has(field)) fields[field] = 'auth.validation.rejected';
    }
    if (Object.keys(fields).length > 0) return { fields, banner: false };
  }
  return { fields: {}, banner: true };
}
