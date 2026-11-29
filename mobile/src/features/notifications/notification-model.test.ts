import { i18n, initI18n } from '@/lib/i18n';
import { routes } from '@/lib/routes';

import { notificationHref, knownNotificationTypes } from './notification-model';
import { formatMonth, notificationSentence } from './notification-text';
import { actorFixture, notificationFixture, notificationsByType } from './test-utils';

initI18n('en');

type Item = Parameters<typeof notificationSentence>[0];
const asItem = (value: object) => value as Item;

const sentence = (notification: object, lang: 'en' | 'tr') =>
  notificationSentence(
    asItem(notification),
    (key, options) => i18n.t(key, { ...options, lng: lang }) as string,
    lang,
  );

describe('notification sentences', () => {
  it('has a sentence for every one of the eight types in English', () => {
    const texts = knownNotificationTypes.map((type) => sentence(notificationsByType[type], 'en'));
    expect(texts).toEqual([
      'Grace Hopper started following you',
      'Grace Hopper wants to follow you',
      'Grace Hopper accepted your follow request',
      'Grace Hopper liked your check-in at Galata Tower',
      'Grace Hopper commented on your check-in at Galata Tower',
      'You earned the Explorer badge',
      'You completed the challenge Five cities',
      'You were the champion of October 2026',
    ]);
  });

  it('has a sentence for every one of the eight types in Turkish', () => {
    const texts = knownNotificationTypes.map((type) => sentence(notificationsByType[type], 'tr'));
    expect(texts).toEqual([
      'Grace Hopper seni takip etmeye başladı',
      'Grace Hopper seni takip etmek istiyor',
      'Grace Hopper takip isteğini kabul etti',
      "Grace Hopper, Galata Tower check-in'ini beğendi",
      "Grace Hopper, Galata Tower check-in'ine yorum yaptı",
      'Explorer rozetini kazandın',
      'Five cities meydan okumasını tamamladın',
      'Ekim 2026 şampiyonusun',
    ]);
  });

  it('falls back to wording without the optional reference', () => {
    const liked = notificationFixture('n', 'CHECKIN_LIKED', {
      actor: actorFixture(),
      checkIn: null,
    });
    expect(sentence(liked, 'en')).toBe('Grace Hopper liked your check-in');
    const badge = notificationFixture('n', 'BADGE_EARNED', { badge: null });
    expect(sentence(badge, 'en')).toBe('You earned a new badge');
    expect(sentence(notificationFixture('n', 'CHALLENGE_COMPLETED'), 'tr')).toBe(
      'Bir meydan okumayı tamamladın',
    );
  });

  it('shows a neutral sentence for a type it does not know', () => {
    const unknown = notificationFixture('n', 'SOMETHING_NEW');
    expect(sentence(unknown, 'en')).toBe('You have a new notification');
    expect(sentence(unknown, 'tr')).toBe('Yeni bir bildirimin var');
  });

  it('formats the champion month in both languages and tolerates a malformed one', () => {
    expect(formatMonth('2026-11', 'en')).toBe('November 2026');
    expect(formatMonth('2026-11', 'tr')).toBe('Kasım 2026');
    expect(formatMonth('soon', 'en')).toBe('soon');
    expect(formatMonth(null, 'en')).toBe('');
  });
});

describe('where a notification leads', () => {
  const href = (n: object, viewer: string | null = 'user-1') => notificationHref(asItem(n), viewer);

  it('opens the actor for follower and accepted notifications', () => {
    expect(href(notificationsByType.NEW_FOLLOWER)).toEqual(routes.user('user-9'));
    expect(href(notificationsByType.FOLLOW_REQUEST_ACCEPTED)).toEqual(routes.user('user-9'));
  });

  it('opens the requests list for a follow request', () => {
    expect(href(notificationsByType.FOLLOW_REQUEST)).toEqual(routes.followRequests);
  });

  it('opens the own profile tab when the actor is the viewer', () => {
    expect(href(notificationsByType.NEW_FOLLOWER, 'user-9')).toEqual(routes.profile);
  });

  it('opens the check-in for a like, and at the comment for a comment', () => {
    expect(href(notificationsByType.CHECKIN_LIKED)).toEqual(routes.checkIn('c1'));
    expect(href(notificationsByType.CHECKIN_COMMENTED)).toEqual(
      routes.checkIn('c1', { commentId: 'm1' }),
    );
  });

  it('opens the badge, the challenges and the leaderboard for the Phase 5 targets', () => {
    expect(href(notificationsByType.BADGE_EARNED)).toEqual(routes.badge('badge-1'));
    expect(href(notificationsByType.CHALLENGE_COMPLETED)).toEqual(routes.challenges);
    expect(href(notificationsByType.MONTHLY_CHAMPION)).toEqual(routes.leaderboard);
  });

  it('opens the badge collection for a badge target without a badge', () => {
    const noBadge = notificationFixture('n', 'BADGE_EARNED', { target: 'BADGE', badge: null });
    expect(href(noBadge)).toEqual(routes.badges);
  });

  it('leads nowhere for a missing reference or an unknown type', () => {
    expect(href(notificationFixture('n', 'NEW_FOLLOWER', { actor: null }))).toBeNull();
    expect(href(notificationFixture('n', 'CHECKIN_LIKED', { target: 'CHECKIN' }))).toBeNull();
    expect(href(notificationFixture('n', 'SOMETHING_NEW', { target: 'USER' }))).toBeNull();
    expect(href(notificationFixture('n', 'NEW_FOLLOWER', { target: 'MOON' }))).toBeNull();
  });
});
