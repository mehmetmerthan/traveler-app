import type { Href } from 'expo-router';

import type { ReportTargetType } from '@/graphql/graphql';

const href = (path: string) => path as Href;
const enc = encodeURIComponent;

/**
 * Every navigable path of the app in one place (DESIGN_SYSTEM section 10). Group folders such as
 * `(auth)` and `(app)` never appear in a URL. Dynamic ids are encoded here so callers cannot
 * build a malformed path. The route files under `app/` are the source of truth; the route-map
 * test fails if a path here has no file.
 */
export const routes = {
  // Signed out
  intro: href('/intro'),
  signIn: href('/sign-in'),
  register: href('/register'),
  verifyEmail: href('/verify-email'),
  forgotPassword: href('/forgot-password'),
  resetPassword: href('/reset-password'),
  /** Verify email for a known address; the address travels in the query. */
  verifyEmailFor: (email: string) => href(`/verify-email?email=${enc(email)}`),
  /** Reset password for a known address (the one the code was requested for). */
  resetPasswordFor: (email: string) => href(`/reset-password?email=${enc(email)}`),
  // Tabs
  home: href('/'),
  explore: href('/explore'),
  /** The full list of one Explore section ("see all"). */
  exploreSection: (slug: 'nearby' | 'popular' | 'badge-places') => href(`/explore/${slug}`),
  leaderboard: href('/leaderboard'),
  profile: href('/profile'),
  // Check-in flow (modal stack) and check-in screens
  newCheckIn: href('/new-check-in'),
  compose: (placeId: string) => href(`/new-check-in/compose?placeId=${enc(placeId)}`),
  checkInResult: (checkInId: string) => href(`/new-check-in/result?checkInId=${enc(checkInId)}`),
  /** A check-in; `commentId` asks the screen to bring that comment into view. */
  checkIn: (checkInId: string, options: { commentId?: string } = {}) =>
    href(
      `/check-in/${enc(checkInId)}${options.commentId ? `?commentId=${enc(options.commentId)}` : ''}`,
    ),
  checkInEdit: (checkInId: string) => href(`/check-in/${enc(checkInId)}/edit`),
  checkInLikers: (checkInId: string) => href(`/check-in/${enc(checkInId)}/likers`),
  /** The full-screen photo viewer of a check-in, opened on the photo at `index` (0-based). */
  checkInPhotos: (checkInId: string, index = 0) =>
    href(`/check-in/${enc(checkInId)}/photos${index > 0 ? `?index=${index}` : ''}`),
  // Places
  place: (placeId: string) => href(`/place/${enc(placeId)}`),
  city: (cityCode: string) => href(`/city/${enc(cityCode)}`),
  search: (query?: string) => href(query ? `/search?q=${enc(query)}` : '/search'),
  // Profiles
  user: (userId: string) => href(`/user/${enc(userId)}`),
  followers: (userId: string) => href(`/user/${enc(userId)}/followers`),
  following: (userId: string) => href(`/user/${enc(userId)}/following`),
  visitMap: (userId: string) => href(`/user/${enc(userId)}/map`),
  statistics: (userId: string) => href(`/user/${enc(userId)}/statistics`),
  editProfile: href('/profile/edit'),
  hometown: href('/profile/hometown'),
  followRequests: href('/follow-requests'),
  // Gamification
  badges: href('/badges'),
  /** The badge collection of another user; the own collection is `badges`. */
  userBadges: (userId: string) => href(`/badges?userId=${enc(userId)}`),
  /** One badge; `userId` shows another user's state, `month` ('YYYY-MM') picks a monthly winner badge. */
  badge: (badgeId: string, options: { userId?: string; month?: string } = {}) => {
    const query = [
      options.userId ? `userId=${enc(options.userId)}` : null,
      options.month ? `month=${enc(options.month)}` : null,
    ].filter(Boolean);
    return href(`/badge/${enc(badgeId)}${query.length > 0 ? `?${query.join('&')}` : ''}`);
  },
  challenges: href('/challenges'),
  // Notifications
  notifications: href('/notifications'),
  // Settings
  settings: href('/settings'),
  settingsAccount: href('/settings/account'),
  settingsPassword: href('/settings/password'),
  settingsPrivacy: href('/settings/privacy'),
  settingsNotifications: href('/settings/notifications'),
  settingsLanguage: href('/settings/language'),
  settingsBlocked: href('/settings/blocked-users'),
  settingsHelp: href('/settings/help'),
  settingsFeedback: href('/settings/feedback'),
  settingsPrivacyPolicy: href('/settings/privacy-policy'),
  settingsTerms: href('/settings/terms'),
  settingsDeleteAccount: href('/settings/delete-account'),
  // Safety (modal routes)
  report: (targetType: ReportTargetType, targetId: string) =>
    href(`/report?targetType=${enc(targetType)}&targetId=${enc(targetId)}`),
  block: (userId: string) => href(`/block/${enc(userId)}`),
  // Development only
  devGallery: href('/dev/gallery'),
  devStatus: href('/dev/status'),
} as const;
