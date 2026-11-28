import { z } from 'zod';

import { nameRule, usernameRule } from '@/features/auth/auth-schemas';

import { socialPlatforms, socialUrlProblem } from './social-links';

/**
 * UX mirror of the contract limit for the biography (`UpdateProfileInput.bio`, D-052). The
 * server decides; the app only shows the counter and stops typing at the limit.
 */
export const bioMaxLength = 160;

const socialLink = z.string().superRefine((value, context) => {
  const problem = socialUrlProblem(value);
  if (problem) context.addIssue({ code: 'custom', message: `profile.validation.link.${problem}` });
});

const links = z.object(
  Object.fromEntries(socialPlatforms.map((platform) => [platform, socialLink])) as Record<
    (typeof socialPlatforms)[number],
    typeof socialLink
  >,
);

/** Messages are i18n keys; `FormField` translates them. */
export const editProfileSchema = z.object({
  firstName: nameRule,
  lastName: nameRule,
  username: usernameRule,
  bio: z.string().max(bioMaxLength, 'profile.validation.bioTooLong'),
  links,
});

export type EditProfileForm = z.infer<typeof editProfileSchema>;
