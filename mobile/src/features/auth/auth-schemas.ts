import { z } from 'zod';

/**
 * Client-side validation mirroring BR-16 and the limits of D-046, for immediate feedback only:
 * the server decides. Messages are i18n keys; `FormField` translates them.
 */

const required = 'auth.validation.required';

export const nameRule = z.string().trim().min(1, required).max(50, 'auth.validation.nameTooLong');

export const usernameRule = z
  .string()
  .trim()
  .min(1, required)
  .min(3, 'auth.validation.usernameLength')
  .max(20, 'auth.validation.usernameLength')
  // The server lowercases uppercase input, so it is accepted here too.
  .regex(/^[A-Za-z0-9._]+$/, 'auth.validation.usernameChars');

const email = z
  .string()
  .trim()
  .min(1, required)
  .max(254, 'auth.validation.emailInvalid')
  .regex(/^[^\s@]+@[^\s@]+\.[^\s@]+$/, 'auth.validation.emailInvalid');

/** BR-16.4: 8 to 128 characters with a letter and a digit. */
export const newPasswordRule = z
  .string()
  .min(1, required)
  .min(8, 'auth.validation.passwordLength')
  .max(128, 'auth.validation.passwordLength')
  .regex(/\p{L}/u, 'auth.validation.passwordLetter')
  .regex(/\d/, 'auth.validation.passwordDigit');

/** A six-digit emailed code. */
const code = z.string().regex(/^\d{6}$/, 'auth.validation.codeInvalid');

export const registerSchema = z
  .object({
    firstName: nameRule,
    lastName: nameRule,
    username: usernameRule,
    email,
    password: newPasswordRule,
    passwordConfirmation: z.string().min(1, required),
  })
  .refine((values) => values.password === values.passwordConfirmation, {
    path: ['passwordConfirmation'],
    message: 'auth.validation.passwordMismatch',
  });

export const loginSchema = z.object({
  login: z.string().trim().min(1, required).max(254, 'auth.validation.loginTooLong'),
  password: z.string().min(1, required).max(128, 'auth.validation.passwordLength'),
});

export const verifyEmailSchema = z.object({ email, code });

export const forgotPasswordSchema = z.object({ email });

export const resetPasswordSchema = z.object({ email, code, newPassword: newPasswordRule });

export type RegisterForm = z.infer<typeof registerSchema>;
export type LoginForm = z.infer<typeof loginSchema>;
export type VerifyEmailForm = z.infer<typeof verifyEmailSchema>;
export type ForgotPasswordForm = z.infer<typeof forgotPasswordSchema>;
export type ResetPasswordForm = z.infer<typeof resetPasswordSchema>;

/** Keeps only digits and at most six of them, so pasted codes such as "123 456" work. */
export function sanitizeCode(value: string): string {
  return value.replace(/\D/g, '').slice(0, 6);
}

export function looksLikeEmail(value: string): boolean {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value.trim());
}
