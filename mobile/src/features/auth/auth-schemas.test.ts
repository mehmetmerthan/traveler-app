import {
  forgotPasswordSchema,
  loginSchema,
  looksLikeEmail,
  registerSchema,
  resetPasswordSchema,
  sanitizeCode,
  verifyEmailSchema,
} from './auth-schemas';

const validRegistration = {
  firstName: 'Ada',
  lastName: 'Lovelace',
  username: 'ada.l_1',
  email: 'ada@example.com',
  password: 'abcdefg1',
  passwordConfirmation: 'abcdefg1',
};

describe('register schema (BR-16.1 to BR-16.4)', () => {
  it('accepts a valid registration', () => {
    expect(registerSchema.safeParse(validRegistration).success).toBe(true);
  });

  it('accepts uppercase usernames, which the server lowercases', () => {
    expect(registerSchema.safeParse({ ...validRegistration, username: 'Ada_L' }).success).toBe(
      true,
    );
  });

  it.each([
    ['firstName', '   ', 'auth.validation.required'],
    ['firstName', 'a'.repeat(51), 'auth.validation.nameTooLong'],
    ['lastName', '', 'auth.validation.required'],
    ['username', 'ab', 'auth.validation.usernameLength'],
    ['username', 'a'.repeat(21), 'auth.validation.usernameLength'],
    ['username', 'ada lovelace', 'auth.validation.usernameChars'],
    ['username', 'ada-l', 'auth.validation.usernameChars'],
    ['email', 'not-an-email', 'auth.validation.emailInvalid'],
    ['email', `${'a'.repeat(250)}@x.com`, 'auth.validation.emailInvalid'],
    ['password', 'abc1', 'auth.validation.passwordLength'],
    ['password', 'a1'.repeat(65), 'auth.validation.passwordLength'],
    ['password', '12345678', 'auth.validation.passwordLetter'],
    ['password', 'abcdefgh', 'auth.validation.passwordDigit'],
  ])('rejects %s = %j with %s', (field, value, message) => {
    const result = registerSchema.safeParse({
      ...validRegistration,
      [field]: value,
      passwordConfirmation: field === 'password' ? value : 'abcdefg1',
    });
    expect(result.success).toBe(false);
    expect(result.error?.issues[0]?.message).toBe(message);
  });

  it('rejects a confirmation that differs, on the confirmation field', () => {
    const result = registerSchema.safeParse({ ...validRegistration, passwordConfirmation: 'zzz' });
    expect(result.success).toBe(false);
    expect(result.error?.issues[0]).toMatchObject({
      path: ['passwordConfirmation'],
      message: 'auth.validation.passwordMismatch',
    });
  });

  it('accepts a password with a non-ASCII letter', () => {
    const password = 'şifre1234';
    expect(
      registerSchema.safeParse({ ...validRegistration, password, passwordConfirmation: password })
        .success,
    ).toBe(true);
  });
});

describe('other schemas', () => {
  it('login needs both values and does not re-check password rules', () => {
    expect(loginSchema.safeParse({ login: 'ada', password: 'x' }).success).toBe(true);
    expect(loginSchema.safeParse({ login: '', password: 'x' }).success).toBe(false);
    expect(loginSchema.safeParse({ login: 'ada', password: '' }).success).toBe(false);
  });

  it('a code is exactly six digits', () => {
    const ok = { email: 'a@b.co', code: '123456' };
    expect(verifyEmailSchema.safeParse(ok).success).toBe(true);
    for (const code of ['12345', '1234567', '12a456', '']) {
      expect(verifyEmailSchema.safeParse({ ...ok, code }).success).toBe(false);
    }
  });

  it('forgot password needs a valid email', () => {
    expect(forgotPasswordSchema.safeParse({ email: 'a@b.co' }).success).toBe(true);
    expect(forgotPasswordSchema.safeParse({ email: 'a@b' }).success).toBe(false);
  });

  it('reset applies the password rules to the new password', () => {
    const base = { email: 'a@b.co', code: '123456' };
    expect(resetPasswordSchema.safeParse({ ...base, newPassword: 'abcdefg1' }).success).toBe(true);
    expect(resetPasswordSchema.safeParse({ ...base, newPassword: 'abcdefgh' }).success).toBe(false);
  });

  it('sanitizeCode keeps up to six digits from pasted text', () => {
    expect(sanitizeCode('123 456')).toBe('123456');
    expect(sanitizeCode('12-34-56-78')).toBe('123456');
    expect(sanitizeCode('abc')).toBe('');
  });

  it('looksLikeEmail', () => {
    expect(looksLikeEmail(' a@b.co ')).toBe(true);
    expect(looksLikeEmail('ada')).toBe(false);
  });
});
