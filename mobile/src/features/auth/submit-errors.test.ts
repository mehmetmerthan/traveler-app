import { AppError } from '@/lib/api';

import { mapSubmitError } from './submit-errors';

const fields = ['username', 'email', 'password'];

describe('mapSubmitError', () => {
  it('puts USERNAME_TAKEN and EMAIL_TAKEN on their fields', () => {
    expect(mapSubmitError(new AppError('USERNAME_TAKEN'), fields)).toEqual({
      fields: { username: 'errors.USERNAME_TAKEN' },
      banner: false,
    });
    expect(mapSubmitError(new AppError('EMAIL_TAKEN'), fields).fields).toEqual({
      email: 'errors.EMAIL_TAKEN',
    });
  });

  it('maps VALIDATION_FAILED.fields onto the fields the form has', () => {
    const error = new AppError('VALIDATION_FAILED', {
      fields: [
        { field: 'password', rule: 'Size' },
        { field: 'unknownField', rule: 'x' },
      ],
    });
    expect(mapSubmitError(error, fields)).toEqual({
      fields: { password: 'auth.validation.rejected' },
      banner: false,
    });
  });

  it('falls back to the banner when nothing maps', () => {
    expect(mapSubmitError(new AppError('VALIDATION_FAILED'), fields).banner).toBe(true);
    expect(
      mapSubmitError(new AppError('VALIDATION_FAILED', { fields: [{ field: 'zzz' }] }), fields)
        .banner,
    ).toBe(true);
    expect(mapSubmitError(new AppError('NETWORK_ERROR'), fields).banner).toBe(true);
    expect(mapSubmitError(new AppError('USERNAME_TAKEN'), ['email']).banner).toBe(true);
  });

  it('shows INVALID_CODE on the code field when the form has one', () => {
    expect(mapSubmitError(new AppError('INVALID_CODE'), ['code']).fields).toEqual({
      code: 'errors.INVALID_CODE',
    });
  });
});
