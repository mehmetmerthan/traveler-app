import { z } from 'zod';

import { newPasswordRule } from '@/features/auth/auth-schemas';

const required = 'auth.validation.required';

/**
 * Change password (BR-16.4) for immediate feedback only; the server decides. Messages are
 * i18n keys that `FormField` translates.
 */
export const changePasswordSchema = z
  .object({
    currentPassword: z.string().min(1, required).max(128, 'auth.validation.passwordLength'),
    newPassword: newPasswordRule,
    newPasswordConfirmation: z.string().min(1, required),
  })
  .refine((values) => values.newPassword === values.newPasswordConfirmation, {
    path: ['newPasswordConfirmation'],
    message: 'auth.validation.passwordMismatch',
  });

export type ChangePasswordForm = z.infer<typeof changePasswordSchema>;

/** UX mirror of `SendFeedbackInput.text`: 1 to 2000 characters after trimming (BR-20.5). */
export const feedbackMaxLength = 2000;
