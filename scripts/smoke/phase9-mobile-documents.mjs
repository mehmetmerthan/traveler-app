// Phase 9 journey: every GraphQL document of the mobile app (mobile/src/graphql, the generated files) against the running backend,
// with real variables from a small journey and no error allowed. The operations are read from the generated files, and the last
// step fails when one of them was not executed (mobile-docs.mjs). The destructive operations come last, with dedicated users:
// Logout (user L) and DeleteAccount (user D). Settings this phase changes (the resend cooldown) are restored in the last step.
import { randomUUID } from 'node:crypto';
import {
  assert, assertEqual, gqlOk, signUp, adminSession, mailIds, waitForMailCode, tinyPng, uploadMedia, uniqueIdentity,
} from './lib.mjs';
import { MobileDocuments } from './mobile-docs.mjs';

const AT = { latitude: 41.0054, longitude: 28.9768 }; // PositionInput (no accuracy)
const SULTANAHMET = { ...AT, accuracyMeters: 10 }; // CheckInPositionInput
const AYASOFYA = { latitude: 41.0086, longitude: 28.9802, accuracyMeters: 10 };
const DEVICE = { label: 'api-smoke mobile', platform: 'ANDROID' };
const NEW_PASSWORD = 'Mobile-Docs-9z';

export const steps = [
  {
    name: 'phase 9: the operations are read from the generated mobile files (77 operations, 19 fragments); the resend cooldown is set to 0',
    async run(ctx) {
      const m = (ctx.p9 = { docs: new MobileDocuments() });
      assertEqual(m.docs.total, 77, 'operations of mobile/src/graphql (update this number with the mobile documents)');
      m.admin = await adminSession();
      const d = await gqlOk(
        'mutation { adminUpdateConfig(input: { key: "auth.codeResendCooldownSeconds", value: "0" }) { key value overridden } }', {}, m.admin.token,
      );
      assertEqual(d.adminUpdateConfig.value, '0', 'cooldown override');
    },
  },
  {
    name: 'phase 9: identity documents (Register, ResendVerificationCode, VerifyEmail, Login, RefreshSession, Me, RequestPasswordReset, ResetPassword, ChangePassword, Ping)',
    async run(ctx) {
      const { docs } = ctx.p9;
      const l = (ctx.p9.l = { ...uniqueIdentity(), firstName: 'Lale', lastName: 'Logout' });
      assertEqual((await docs.run('Ping')).ping, 'pong', 'Ping');
      const reg = await docs.run('Register', {
        input: { firstName: l.firstName, lastName: l.lastName, username: l.username, email: l.email, password: l.password, passwordConfirmation: l.password },
      });
      assertEqual(reg.register.email, l.email, 'Register.email');
      await waitForMailCode(l.email); // the registration mail has arrived; the resend must produce a newer one
      const first = await mailIds(l.email);
      await docs.run('ResendVerificationCode', { input: { email: l.email } });
      const code = await waitForMailCode(l.email, { exclude: first });
      const verified = await docs.run('VerifyEmail', { input: { email: l.email, code, device: DEVICE } });
      assertEqual(verified.verifyEmail.account.emailVerified, true, 'VerifyEmail.emailVerified');
      l.id = verified.verifyEmail.account.id;
      const login = await docs.run('Login', { input: { login: l.username, password: l.password, device: DEVICE } });
      let session = login.login;
      const refreshed = await docs.run('RefreshSession', { input: { refreshToken: session.refreshToken } });
      session = refreshed.refreshSession;
      assertEqual((await docs.run('Me', {}, session.accessToken)).me.id, l.id, 'Me.id');

      const seen = await mailIds(l.email);
      await docs.run('RequestPasswordReset', { input: { email: l.email } });
      const resetCode = await waitForMailCode(l.email, { exclude: seen });
      const reset = await docs.run('ResetPassword', { input: { email: l.email, code: resetCode, newPassword: NEW_PASSWORD, device: DEVICE } });
      l.password = NEW_PASSWORD;
      l.token = reset.resetPassword.accessToken;
      l.refreshToken = reset.resetPassword.refreshToken;
      const changed = `${NEW_PASSWORD}-2`;
      assertEqual((await docs.run('ChangePassword', { input: { currentPassword: NEW_PASSWORD, newPassword: changed } }, l.token)).changePassword.success, true, 'ChangePassword');
      l.password = changed;
      const again = await docs.run('Login', { input: { login: l.email, password: l.password, device: DEVICE } });
      l.token = again.login.accessToken;
      l.refreshToken = again.login.refreshToken;
    },
  },
  {
    name: 'phase 9: five users for the journey (M1 to M3 and D) and the profile, settings and static documents',
    async run(ctx) {
      const { docs } = ctx.p9;
      const m = ctx.p9;
      m.m1 = await signUp('Mine', 'Smoke', { label: 'api-smoke p9 m1' });
      m.m2 = await signUp('Mira', 'Smoke', { label: 'api-smoke p9 m2' });
      m.m3 = await signUp('Metin', 'Smoke', { label: 'api-smoke p9 m3' });
      m.d = await signUp('Deniz', 'Delete', { label: 'api-smoke p9 d' });
      const t = m.m1.token;
      const own = await docs.run('OwnProfile', {}, t);
      assertEqual(own.me.id, m.m1.id, 'OwnProfile.me.id');
      const provinces = await docs.run('Provinces', {}, t);
      assertEqual(provinces.provinces.length, 81, 'Provinces');
      await docs.run('UpdateProfile', { input: { bio: 'Mobile documents', firstName: 'Mine', lastName: 'Smoker' } }, t);
      await docs.run('SetHometown', { input: { provinceCode: '34' } }, t);
      await docs.run('SetSocialLinks', { input: { links: [{ platform: 'WEBSITE', url: 'https://example.com/mobile' }] } }, t);
      await docs.run('SetLanguage', { input: { language: 'EN' } }, t);
      await docs.run('SetLanguage', { input: { language: 'TR' } }, t);
      await docs.run('SetProfilePrivacy', { input: { isPrivate: true } }, m.m3.token);
      const prefs = await docs.run('NotificationPreferences', {}, t);
      assertEqual(prefs.notificationPreferences.length, 8, 'NotificationPreferences');
      await docs.run('UpdateNotificationPreference', { input: { type: 'CHECKIN_LIKED', pushEnabled: false } }, t);
      await docs.run('UpdateNotificationPreference', { input: { type: 'CHECKIN_LIKED', pushEnabled: true } }, t);
      for (const slug of ['HELP', 'PRIVACY_POLICY', 'TERMS_OF_USE']) {
        assert((await docs.run('StaticPage', { slug }, t)).staticPage.body.length > 40, `StaticPage ${slug}`);
      }
      await docs.run('SendFeedback', { input: { text: `Mobile documents feedback ${m.m1.username}`, appVersion: '1.0.0' } }, t);
      const token = `ExponentPushToken[${m.m1.username.slice(3)}abcdefgh]`;
      await docs.run('RegisterPushToken', { input: { token, platform: 'ANDROID' } }, t);
      await docs.run('UnregisterPushToken', { input: { token } }, t);
      assertEqual((await docs.run('CommentRules', {}, t)).commentRules.maxLength > 0, true, 'CommentRules');
      assertEqual((await docs.run('CheckInRules', {}, t)).checkInRules.maxPhotos > 0, true, 'CheckInRules');
    },
  },
  {
    name: 'phase 9: places and explore documents (NearbyPlaces, SearchPlaces, PlaceCard, PlaceDetail, ExploreSections, ExploreSection, SearchCities, City, CityPlaces)',
    async run(ctx) {
      const { docs, m1 } = ctx.p9;
      const t = m1.token;
      const nearby = await docs.run('NearbyPlaces', { position: AT, query: null }, t);
      const first = nearby.nearbyPlaces[0];
      assertEqual(first.place.name, 'Sultanahmet Camii', 'NearbyPlaces nearest');
      ctx.p9.placeId = first.place.id;
      const search = await docs.run('SearchPlaces', { text: 'Ayasofya' }, t);
      ctx.p9.ayasofyaId = search.searchPlaces.find((r) => r.place.name === 'Ayasofya').place.id;
      await docs.run('PlaceCard', { id: ctx.p9.placeId }, t);
      await docs.run('PlaceDetail', { id: ctx.p9.placeId }, t);
      const sections = await docs.run('ExploreSections', { position: AT }, t);
      assert(sections.exploreSections.length >= 2, 'ExploreSections');
      await docs.run('ExploreSections', {}, t);
      for (const kind of ['NEARBY', 'POPULAR', 'BADGE_PLACES']) await docs.run('ExploreSection', { kind, position: AT, after: null }, t);
      const cities = await docs.run('SearchCities', { text: 'istanbul', after: null }, t);
      const code = cities.searchCities.edges[0].node.code;
      assertEqual(code, '34', 'SearchCities code');
      await docs.run('City', { code }, t);
      for (const group of ['LANDMARKS', 'HISTORIC_TOURIST', 'OTHER']) await docs.run('CityPlaces', { code, group, after: null }, t);
    },
  },
  {
    name: 'phase 9: check-ins, journal, visit map and feed documents (CreateCheckIn, CheckIn, UserCheckIns, UserPlaceCheckIns, PlaceCheckIns, UpdateCheckIn, VisitMap, HomeFeed)',
    async run(ctx) {
      const { docs, m1, m2, m3, placeId } = ctx.p9;
      const photo = await uploadMedia(tinyPng(), m1.token);
      assertEqual(photo.status, 201, 'photo upload');
      const make = async (user, caption, mediaIds = [], placeOverride = placeId, position = SULTANAHMET) => (await docs.run('CreateCheckIn', {
        input: { clientRequestId: randomUUID(), placeId: placeOverride, position, caption, mediaIds },
      }, user.token)).createCheckIn;
      const c1 = await make(m1, 'M1 at Sultanahmet', [photo.body.id]);
      assertEqual(c1.scoringEligible, true, 'CreateCheckIn scores');
      assert(c1.newBadges.length >= 3, 'the first check-in earns badges');
      ctx.p9.c1 = c1.checkIn.id;
      ctx.p9.c1Photo = c1.checkIn.photos[0].id;
      const c1b = await make(m1, 'M1 at Ayasofya', [], ctx.p9.ayasofyaId, AYASOFYA);
      ctx.p9.c1b = c1b.checkIn.id;
      ctx.p9.c2 = (await make(m2, 'M2 at Sultanahmet')).checkIn.id;
      ctx.p9.c3 = (await make(m3, 'M3 (private) at Sultanahmet')).checkIn.id;
      const t = m1.token;
      assertEqual((await docs.run('CheckIn', { id: ctx.p9.c1 }, t)).checkIn.id, ctx.p9.c1, 'CheckIn');
      const journal = await docs.run('UserCheckIns', { userId: m1.id, after: null }, t);
      assertEqual(journal.userCheckIns.edges.length, 2, 'UserCheckIns of M1');
      const atPlace = await docs.run('UserPlaceCheckIns', { userId: m1.id, placeId, after: null }, t);
      assertEqual(atPlace.userCheckIns.edges.length, 1, 'UserPlaceCheckIns');
      const there = await docs.run('PlaceCheckIns', { placeId, after: null }, t);
      assert(there.placeCheckIns.edges.some((e) => e.node.id === ctx.p9.c1), 'PlaceCheckIns lists the check-in');
      const edited = await docs.run('UpdateCheckIn', { input: { checkInId: ctx.p9.c1, caption: 'M1 at Sultanahmet (edited)' } }, t);
      assertEqual(edited.updateCheckIn.checkIn.caption, 'M1 at Sultanahmet (edited)', 'UpdateCheckIn');
      const map = await docs.run('VisitMap', { userId: m1.id }, t);
      assertEqual(map.visitedPlaces.length, 2, 'VisitMap places');
      await docs.run('HomeFeed', { after: null }, t);
    },
  },
  {
    name: 'phase 9: social documents (Follow, requests, accept, reject, cancel, remove, Followers, Following, Unfollow, UserProfile, SearchUsers)',
    async run(ctx) {
      const { docs, m1, m2, m3, d } = ctx.p9;
      // M2 follows M1 (public) and requests M3 (private); M3 accepts M2 and rejects D; M1 requests M3 and cancels; M1 removes M2.
      const f1 = await docs.run('Follow', { input: { userId: m1.id } }, m2.token);
      assertEqual(f1.follow.user.viewerRelationship, 'FOLLOWING', 'Follow a public user');
      const f2 = await docs.run('Follow', { input: { userId: m3.id } }, m2.token);
      assertEqual(f2.follow.user.viewerRelationship, 'REQUESTED', 'Follow a private user');
      await docs.run('Follow', { input: { userId: m3.id } }, d.token);
      const incoming = await docs.run('IncomingFollowRequests', { after: null }, m3.token);
      assertEqual(incoming.incomingFollowRequests.edges.length, 2, 'IncomingFollowRequests');
      assertEqual((await docs.run('IncomingFollowRequestCount', {}, m3.token)).incomingFollowRequestCount, 2, 'IncomingFollowRequestCount');
      await docs.run('AcceptFollowRequest', { input: { userId: m2.id } }, m3.token);
      await docs.run('RejectFollowRequest', { input: { userId: d.id } }, m3.token);
      await docs.run('Follow', { input: { userId: m3.id } }, m1.token);
      await docs.run('CancelFollowRequest', { input: { userId: m3.id } }, m1.token);
      const followers = await docs.run('Followers', { userId: m1.id, after: null }, m1.token);
      assertEqual(followers.followers.edges.length, 1, 'Followers of M1');
      const following = await docs.run('Following', { userId: m2.id, after: null }, m2.token);
      assertEqual(following.following.edges.length, 2, 'Following of M2');
      assert((await docs.run('UserProfile', { userId: m3.id }, m2.token)).user.viewerRelationship === 'FOLLOWING', 'UserProfile of M3 as M2');
      await docs.run('UserProfile', { userId: m1.id }, m2.token);
      const found = await docs.run('SearchUsers', { text: m1.username, after: null }, m2.token);
      assert(found.searchUsers.edges.some((e) => e.node.id === m1.id), 'SearchUsers finds M1');
      await docs.run('Unfollow', { input: { userId: m3.id } }, m2.token);
      await docs.run('Follow', { input: { userId: m3.id } }, m2.token);
      await docs.run('AcceptFollowRequest', { input: { userId: m2.id } }, m3.token);
      await docs.run('RemoveFollower', { input: { userId: m2.id } }, m1.token);
      assertEqual((await docs.run('Followers', { userId: m1.id, after: null }, m1.token)).followers.edges.length, 0, 'RemoveFollower');
      await docs.run('Follow', { input: { userId: m1.id } }, m2.token);
    },
  },
  {
    name: 'phase 9: likes, comments and notification documents (LikeCheckIn, CheckInLikers, UnlikeCheckIn, AddComment, Comments, DeleteComment, Notifications, Notification, UnreadNotificationCount, MarkNotificationRead, MarkAllNotificationsRead)',
    async run(ctx) {
      const { docs, m1, m2, c1 } = ctx.p9;
      const liked = await docs.run('LikeCheckIn', { input: { checkInId: c1 } }, m2.token);
      assertEqual(liked.likeCheckIn.checkIn.likeCount, 1, 'LikeCheckIn');
      const likers = await docs.run('CheckInLikers', { checkInId: c1, after: null }, m1.token);
      assertEqual(likers.checkInLikers.edges[0].node.id, m2.id, 'CheckInLikers');
      const added = await docs.run('AddComment', { input: { checkInId: c1, body: 'Nice one from M2' } }, m2.token);
      const commentId = added.addComment.comment.id;
      const comments = await docs.run('Comments', { checkInId: c1, after: null }, m1.token);
      assertEqual(comments.comments.edges.length, 1, 'Comments');
      const notes = await docs.run('Notifications', { after: null }, m1.token);
      const types = notes.notifications.edges.map((e) => e.node.type);
      assert(types.includes('CHECKIN_LIKED') && types.includes('CHECKIN_COMMENTED') && types.includes('NEW_FOLLOWER'), `Notifications of M1: ${types}`);
      const unread = await docs.run('UnreadNotificationCount', {}, m1.token);
      assertEqual(unread.unreadNotificationCount, notes.notifications.edges.length, 'every notification of M1 is unread');
      const one = notes.notifications.edges[0].node;
      assertEqual((await docs.run('Notification', { id: one.id }, m1.token)).notification.id, one.id, 'Notification');
      const read = await docs.run('MarkNotificationRead', { input: { notificationId: one.id } }, m1.token);
      assertEqual(read.markNotificationRead.unreadCount, unread.unreadNotificationCount - 1, 'MarkNotificationRead');
      const all = await docs.run('MarkAllNotificationsRead', {}, m1.token);
      assertEqual(all.markAllNotificationsRead.unreadCount, 0, 'MarkAllNotificationsRead');
      await docs.run('DeleteComment', { input: { commentId } }, m2.token);
      await docs.run('UnlikeCheckIn', { input: { checkInId: c1 } }, m2.token);
    },
  },
  {
    name: 'phase 9: gamification and statistics documents (BadgeCollection, BadgeDetail, Challenges, Leaderboard, UserStatistics) and moderation (ReportContent, BlockUser, BlockedUsers, UnblockUser)',
    async run(ctx) {
      const { docs, m1, m2, m3, d, c1 } = ctx.p9;
      const t = m1.token;
      const collection = await docs.run('BadgeCollection', { userId: m1.id }, t);
      const earned = collection.badgeCollection.badges.filter((b) => b.isEarned);
      assert(earned.length >= 3, 'BadgeCollection shows the earned badges');
      const detail = await docs.run('BadgeDetail', { id: earned[0].badge.id, userId: m1.id, month: null }, t);
      assertEqual(detail.badge.isEarned, true, 'BadgeDetail');
      await docs.run('BadgeDetail', { id: earned[0].badge.id }, t);
      await docs.run('BadgeCollection', { userId: m3.id }, t);
      for (const section of ['ACTIVE', 'COMPLETED', 'PAST']) await docs.run('Challenges', { section, first: 20, after: null }, t);
      for (const audience of ['FRIENDS', 'GLOBAL']) {
        for (const period of ['THIS_MONTH', 'ALL_TIME']) {
          const board = await docs.run('Leaderboard', { audience, period, first: 20, after: null }, t);
          assertEqual(board.leaderboard.viewer.isRanked, true, `Leaderboard ${audience} ${period} ranks M1`);
        }
      }
      const stats = await docs.run('UserStatistics', { userId: m1.id }, t);
      assertEqual(stats.userStatistics.totalCheckIns, 2, 'UserStatistics.totalCheckIns');
      await docs.run('UserStatistics', { userId: m3.id }, m2.token);

      const rep = await docs.run('ReportContent', { input: { targetType: 'CHECKIN', targetId: c1, reason: 'SPAM', note: 'mobile document' } }, m2.token);
      assertEqual(rep.reportContent.alreadyReported, false, 'ReportContent');
      const blocked = await docs.run('BlockUser', { input: { userId: d.id } }, t);
      assertEqual(blocked.blockUser.isBlocked, true, 'BlockUser');
      const list = await docs.run('BlockedUsers', { after: null }, t);
      assertEqual(list.blockedUsers.edges[0].node.id, d.id, 'BlockedUsers');
      const un = await docs.run('UnblockUser', { input: { userId: d.id } }, t);
      assertEqual(un.unblockUser.isBlocked, false, 'UnblockUser');
    },
  },
  {
    name: 'phase 9: DeleteCheckIn, then the destructive documents last (Logout of user L, DeleteAccount of user D), the cooldown is restored and every document must have run',
    async run(ctx) {
      const { docs, m1, m2, m3, d, l } = ctx.p9;
      for (const [user, id] of [[m1, ctx.p9.c1], [m1, ctx.p9.c1b], [m2, ctx.p9.c2], [m3, ctx.p9.c3]]) {
        const r = await docs.run('DeleteCheckIn', { input: { checkInId: id } }, user.token);
        assertEqual(r.deleteCheckIn.success, true, 'DeleteCheckIn');
      }
      await docs.run('Logout', { input: { refreshToken: l.refreshToken } }, l.token);
      const dead = await (await import('./lib.mjs')).gql('{ me { id } }', {}, l.token);
      assertEqual(dead.code, 'UNAUTHENTICATED', 'the session of Logout is gone');
      assertEqual((await docs.run('DeleteAccount', { input: { password: d.password } }, d.token)).deleteAccount.success, true, 'DeleteAccount');

      const restored = await gqlOk(
        'mutation { adminUpdateConfig(input: { key: "auth.codeResendCooldownSeconds", value: null }) { value overridden } }', {}, ctx.p9.admin.token,
      );
      assertEqual(restored.adminUpdateConfig.overridden, false, 'the cooldown override is removed');
      assertEqual(restored.adminUpdateConfig.value, '60', 'the cooldown default is back');
      const { executed, total } = docs.finish();
      console.log(`MOBILE-DOCUMENTS: ${executed} of ${total} executed`);
    },
  },
];
