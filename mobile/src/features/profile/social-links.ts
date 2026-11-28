import type { IconName } from '@/ui';

/** The platforms of the contract (`SocialPlatform`, D-052), in the order the UI lists them. */
export const socialPlatforms = [
  'INSTAGRAM',
  'X',
  'FACEBOOK',
  'TIKTOK',
  'YOUTUBE',
  'LINKEDIN',
  'WEBSITE',
] as const;

export type SocialPlatformCode = (typeof socialPlatforms)[number];

export const socialPlatformIcons: Record<SocialPlatformCode, IconName> = {
  INSTAGRAM: 'instagram',
  X: 'twitter',
  FACEBOOK: 'facebook',
  TIKTOK: 'music-note-outline',
  YOUTUBE: 'youtube',
  LINKEDIN: 'linkedin',
  WEBSITE: 'web',
};

/**
 * UX mirror of the contract limit (`SocialLinkInput.url`: at most 200 characters). The server
 * validates; this only gives immediate feedback.
 */
export const socialUrlMaxLength = 200;

export type SocialUrlProblem = 'https' | 'invalid' | 'tooLong';

/**
 * Client-side check of one social link, mirroring `SocialLinkInput.url` for immediate feedback:
 * https scheme only, a host, no credentials, no whitespace, at most 200 characters. An empty
 * value means "no link" and is valid. Returns the problem, or `null` when the value is fine.
 */
export function socialUrlProblem(value: string): SocialUrlProblem | null {
  const url = value.trim();
  if (url === '') return null;
  if (url.length > socialUrlMaxLength) return 'tooLong';
  if (/\s/.test(url)) return 'invalid';
  const match = /^([a-z][a-z0-9+.-]*):\/\/([^/?#]*)(.*)$/i.exec(url);
  if (!match) return /^https?:?\/?\/?$/i.test(url) ? 'invalid' : 'https';
  if (match[1].toLowerCase() !== 'https') return 'https';
  const authority = match[2];
  if (authority.includes('@')) return 'invalid';
  const host = authority.replace(/:\d*$/, '');
  if (!/^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)*$/i.test(host)) {
    return 'invalid';
  }
  return null;
}

export type SocialLinkValues = Record<SocialPlatformCode, string>;

export function emptySocialLinks(): SocialLinkValues {
  return Object.fromEntries(socialPlatforms.map((platform) => [platform, ''])) as SocialLinkValues;
}

/** Form values from the links the server returned. Unknown platforms are ignored. */
export function socialLinksToValues(
  links: readonly { platform: string; url: string }[],
): SocialLinkValues {
  const values = emptySocialLinks();
  for (const link of links) {
    if ((socialPlatforms as readonly string[]).includes(link.platform)) {
      values[link.platform as SocialPlatformCode] = link.url;
    }
  }
  return values;
}

/** The complete set to send to `setSocialLinks`: filled platforms only, trimmed, in list order. */
export function valuesToSocialLinks(
  values: SocialLinkValues,
): { platform: SocialPlatformCode; url: string }[] {
  return socialPlatforms
    .map((platform) => ({ platform, url: values[platform].trim() }))
    .filter((link) => link.url !== '');
}

export function sameSocialLinks(a: SocialLinkValues, b: SocialLinkValues): boolean {
  return socialPlatforms.every((platform) => a[platform].trim() === b[platform].trim());
}
