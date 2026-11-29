// Phase 4 journey: follow, follow requests, privacy, feed, likes, comments, notifications, search, reports, blocking
// (docs/architecture/TESTING.md section 1.4). Three fresh users: A (public), B (public, the follower) and C (turns private).
// The Phase 3 module deletes its own check-ins, so this module creates the ones it needs at the seeded landmark.
import { randomUUID } from 'node:crypto';
import {
  assert, assertEqual, gql, gqlOk, waitForMailCode, tinyPng, uploadMedia, download, uniqueIdentity,
} from './lib.mjs';

const DEVICE = { latitude: 41.00545, longitude: 28.97687, accuracyMeters: 12 };
const CHECKIN = 'id caption likeCount commentCount viewerHasLiked author { id } photos { id url }';
const USER = 'id isPrivate isContentHidden viewerRelationship followersCount followingCount followsViewer hasRequestedViewer';
const FOLLOW = `mutation($u: ID!) { follow(input: { userId: $u }) { user { ${USER} } viewer { followingCount } } }`;
const USER_Q = `query($u: ID!) { user(id: $u) { ${USER} } }`;
const FEED = 'query { homeFeed(first: 50) { edges { node { id author { id } } } } }';
const JOURNAL = 'query($u: ID!) { userCheckIns(userId: $u) { edges { node { id } } } }';
const NOTES = `query { unreadNotificationCount
  notifications(first: 50) { edges { node { id type target isRead actor { id } checkIn { id } comment { id } } } } }`;

/** Letters only, derived from a unique username, so a name can be searched without matching earlier runs' users. */
function letters(username) {
  return username.slice(3).replace(/[0-9]/g, (d) => 'abcdefghij'[Number(d)]);
}

async function signUp(ctx, key, firstName, lastName) {
  const id = uniqueIdentity();
  await gqlOk(
    'mutation($i: RegisterInput!) { register(input: $i) { email } }',
    { i: { firstName, lastName, username: id.username, email: id.email, password: id.password, passwordConfirmation: id.password } },
  );
  const code = await waitForMailCode(id.email);
  const d = await gqlOk(
    'mutation($i: VerifyEmailInput!) { verifyEmail(input: $i) { accessToken account { id username } } }',
    { i: { email: id.email, code, device: { label: `api-smoke p4 ${key}`, platform: 'ANDROID' } } },
  );
  ctx.p4[key] = { ...id, token: d.verifyEmail.accessToken, id: d.verifyEmail.account.id, firstName, lastName };
}

async function checkIn(u, caption, withPhoto, placeId) {
  const input = { clientRequestId: randomUUID(), placeId, position: DEVICE, caption };
  if (withPhoto) {
    const up = await uploadMedia(tinyPng(), u.token);
    assertEqual(up.status, 201, 'photo upload status');
    input.mediaIds = [up.body.id];
  }
  const d = await gqlOk(`mutation($i: CreateCheckInInput!) { createCheckIn(input: $i) { checkIn { ${CHECKIN} } } }`, { i: input }, u.token);
  return d.createCheckIn.checkIn;
}

const feedIds = async (u) => (await gqlOk(FEED, {}, u.token)).homeFeed.edges.map((e) => e.node.id);
const typesOf = (d) => d.notifications.edges.map((e) => e.node.type);

// Phase 5: the first check-in of A and of C at the landmark earns three badges (LM_SULTANAHMET, CITY_ISTANBUL, ACH_FIRST_STEP) and
// completes the challenge BADGE_COMPLETION, so each of them owns four more notifications, all older than the social ones of this
// module. They are created in the one transaction of the check-in, so only their set is asserted, not their order.
const AWARD_TYPES = ['BADGE_EARNED', 'BADGE_EARNED', 'BADGE_EARNED', 'CHALLENGE_COMPLETED'];

/** The notification types of a user: the social ones newest first, then exactly the four award notifications of the check-in. */
function assertTypesWithAwards(d, social, what) {
  const types = typesOf(d);
  assertEqual(JSON.stringify(types.slice(0, social.length)), JSON.stringify(social), `${what}: social types, newest first`);
  assertEqual(JSON.stringify(types.slice(social.length).sort()), JSON.stringify(AWARD_TYPES), `${what}: award notifications of the check-in`);
}

export const steps = [
  {
    name: 'phase 4: register and verify three users (A public, B follower, C to become private)',
    async run(ctx) {
      ctx.p4 = {};
      await signUp(ctx, 'a', 'Alper', 'Smoke');
      // B has Turkish letters in the name so that the folded search is meaningful.
      const tag = letters(uniqueIdentity().username);
      await signUp(ctx, 'b', 'Işıl', `Ç${tag}`);
      await signUp(ctx, 'c', 'Cemre', 'Smoke');
      assert(new Set([ctx.p4.a.id, ctx.p4.b.id, ctx.p4.c.id]).size === 3, 'the three users share an id');
    },
  },
  {
    name: 'setProfilePrivacy makes C private; A and C check in at the landmark (C with a photo)',
    async run(ctx) {
      const { a, c } = ctx.p4;
      const d = await gqlOk('mutation { setProfilePrivacy(input: { isPrivate: true }) { user { isPrivate } } }', {}, c.token);
      assertEqual(d.setProfilePrivacy.user.isPrivate, true, 'C isPrivate');
      ctx.p4.placeId = ctx.p3.place.id;
      ctx.p4.ca = await checkIn(a, 'A at the landmark', false, ctx.p4.placeId);
      ctx.p4.cc = await checkIn(c, 'C at the landmark', true, ctx.p4.placeId);
      assertEqual(ctx.p4.ca.likeCount, 0, 'new check-in likeCount');
      assertEqual(ctx.p4.ca.viewerHasLiked, false, 'new check-in viewerHasLiked');
    },
  },
  {
    name: 'follow a public account: B follows A (FOLLOWING, counts, NEW_FOLLOWER for A)',
    async run(ctx) {
      const { a, b } = ctx.p4;
      const d = await gqlOk(FOLLOW, { u: a.id }, b.token);
      assertEqual(d.follow.user.viewerRelationship, 'FOLLOWING', 'B to A relationship');
      assertEqual(d.follow.user.followersCount, 1, 'A followersCount');
      assertEqual(d.follow.viewer.followingCount, 1, 'B followingCount');
      const again = await gqlOk(FOLLOW, { u: a.id }, b.token);
      assertEqual(again.follow.user.followersCount, 1, 'following again changes nothing');
      const seen = await gqlOk(USER_Q, { u: a.id }, b.token);
      assertEqual(seen.user.viewerRelationship, 'FOLLOWING', 'user(A) as B');
      const back = await gqlOk(USER_Q, { u: b.id }, a.token);
      assertEqual(back.user.followsViewer, true, 'B followsViewer as seen by A');
      const n = await gqlOk(NOTES, {}, a.token);
      assertTypesWithAwards(n, ['NEW_FOLLOWER'], 'A notification types');
      assertEqual(n.notifications.edges[0].node.actor.id, b.id, 'NEW_FOLLOWER actor');
      assertEqual(n.notifications.edges[0].node.target, 'USER', 'NEW_FOLLOWER target');
    },
  },
  {
    name: 'follow a private account: A requests C (REQUESTED), C sees the request, only C is notified',
    async run(ctx) {
      const { a, c } = ctx.p4;
      const d = await gqlOk(FOLLOW, { u: c.id }, a.token);
      assertEqual(d.follow.user.viewerRelationship, 'REQUESTED', 'A to C relationship');
      assertEqual(d.follow.user.followersCount, 0, 'C followersCount before acceptance');
      const r = await gqlOk(
        'query { incomingFollowRequestCount incomingFollowRequests { edges { node { user { id } } } } }', {}, c.token,
      );
      assertEqual(r.incomingFollowRequestCount, 1, 'incomingFollowRequestCount');
      assertEqual(JSON.stringify(r.incomingFollowRequests.edges.map((e) => e.node.user.id)), JSON.stringify([a.id]), 'incoming requests');
      const cn = await gqlOk(NOTES, {}, c.token);
      assertTypesWithAwards(cn, ['FOLLOW_REQUEST'], 'C notification types');
      const an = await gqlOk(NOTES, {}, a.token);
      assertTypesWithAwards(an, ['NEW_FOLLOWER'], 'A gets nothing social for the pending request');
      const flag = await gqlOk(USER_Q, { u: a.id }, c.token);
      assertEqual(flag.user.hasRequestedViewer, true, 'hasRequestedViewer as seen by C');
    },
  },
  {
    name: 'privacy probe: before the acceptance A cannot read C content (every read must be refused)',
    async run(ctx) {
      const { a, c, cc } = ctx.p4;
      const j = await gqlOk(JOURNAL, { u: c.id }, a.token);
      assertEqual(j.userCheckIns.edges.length, 0, 'userCheckIns(C) as a non-follower');
      const u = await gqlOk(USER_Q, { u: c.id }, a.token);
      assertEqual(u.user.isContentHidden, true, 'user(C).isContentHidden');
      const one = await gql('query($id: ID!) { checkIn(id: $id) { id } }', { id: cc.id }, a.token);
      assertEqual(one.code, 'NOT_FOUND', 'checkIn(C check-in) as a non-follower');
      assert(one.data === null || one.data.checkIn === null, 'the hidden check-in leaked data');
      const photo = await download(cc.photos[0].url, a.token);
      assert(photo.status !== 200, `the C photo was served to A (HTTP ${photo.status})`);
      assertEqual(photo.status, 404, 'C photo status for A');
      const feed = await feedIds(a);
      assert(!feed.includes(cc.id), 'the C check-in is in the home feed of A before the acceptance');
      const like = await gql(
        'mutation($i: LikeCheckInInput!) { likeCheckIn(input: $i) { checkIn { id } } }', { i: { checkInId: cc.id } }, a.token,
      );
      assertEqual(like.code, 'NOT_FOUND', 'likeCheckIn on hidden content');
      const own = await download(cc.photos[0].url, c.token);
      assertEqual(own.status, 200, 'C photo for the owner');
    },
  },
  {
    name: 'acceptFollowRequest: C accepts, A is FOLLOWING and gets FOLLOW_REQUEST_ACCEPTED',
    async run(ctx) {
      const { a, c } = ctx.p4;
      const d = await gqlOk(
        `mutation($u: ID!) { acceptFollowRequest(input: { userId: $u }) { user { ${USER} } } }`, { u: a.id }, c.token,
      );
      assertEqual(d.acceptFollowRequest.user.followsViewer, true, 'A followsViewer for C');
      const r = await gqlOk('query { incomingFollowRequestCount }', {}, c.token);
      assertEqual(r.incomingFollowRequestCount, 0, 'request count after accept');
      const u = await gqlOk(USER_Q, { u: c.id }, a.token);
      assertEqual(u.user.viewerRelationship, 'FOLLOWING', 'A to C after accept');
      assertEqual(u.user.isContentHidden, false, 'isContentHidden after accept');
      assertEqual(u.user.followersCount, 1, 'C followersCount');
      const an = await gqlOk(NOTES, {}, a.token);
      assertTypesWithAwards(an, ['FOLLOW_REQUEST_ACCEPTED', 'NEW_FOLLOWER'], 'A notification types after accept');
    },
  },
  {
    name: 'privacy probe, after the acceptance: the same reads now succeed for A',
    async run(ctx) {
      const { a, c, cc } = ctx.p4;
      const j = await gqlOk(JOURNAL, { u: c.id }, a.token);
      assertEqual(j.userCheckIns.edges.length, 1, 'userCheckIns(C) as a follower');
      const one = await gqlOk('query($id: ID!) { checkIn(id: $id) { id caption } }', { id: cc.id }, a.token);
      assertEqual(one.checkIn.caption, 'C at the landmark', 'checkIn(C check-in) as a follower');
      const photo = await download(cc.photos[0].url, a.token);
      assertEqual(photo.status, 200, 'C photo for a follower');
      assert(photo.bytes.length > 0, 'C photo body is empty');
    },
  },
  {
    name: 'home feeds: B sees A only, A sees C and own, C sees own only (nobody sees what they may not)',
    async run(ctx) {
      const { a, b, c, ca, cc } = ctx.p4;
      assertEqual(JSON.stringify(await feedIds(b)), JSON.stringify([ca.id]), 'feed of B');
      const fa = await feedIds(a);
      assertEqual(JSON.stringify([...fa].sort()), JSON.stringify([ca.id, cc.id].sort()), 'feed of A');
      assertEqual(fa[0], cc.id, 'newest check-in first in the feed of A');
      assertEqual(JSON.stringify(await feedIds(c)), JSON.stringify([cc.id]), 'feed of C');
      const stranger = await gql('query($id: ID!) { checkIn(id: $id) { id } }', { id: cc.id }, b.token);
      assertEqual(stranger.code, 'NOT_FOUND', 'B reading the private check-in of C');
    },
  },
  {
    name: 'like and comment: B likes and comments on A check-in; A is notified; A own comment is not',
    async run(ctx) {
      const { a, b, ca } = ctx.p4;
      const l = await gqlOk(
        `mutation($i: LikeCheckInInput!) { likeCheckIn(input: $i) { checkIn { ${CHECKIN} } } }`, { i: { checkInId: ca.id } }, b.token,
      );
      assertEqual(l.likeCheckIn.checkIn.likeCount, 1, 'likeCount');
      assertEqual(l.likeCheckIn.checkIn.viewerHasLiked, true, 'viewerHasLiked');
      const again = await gqlOk(
        'mutation($i: LikeCheckInInput!) { likeCheckIn(input: $i) { checkIn { likeCount } } }', { i: { checkInId: ca.id } }, b.token,
      );
      assertEqual(again.likeCheckIn.checkIn.likeCount, 1, 'likeCount after a second like');
      const likers = await gqlOk(
        'query($id: ID!) { checkInLikers(checkInId: $id) { edges { node { id } } } }', { id: ca.id }, a.token,
      );
      assertEqual(likers.checkInLikers.edges[0]?.node.id, b.id, 'first liker');
      const cm = await gqlOk(
        'mutation($i: AddCommentInput!) { addComment(input: $i) { comment { id body author { id } } checkIn { commentCount } } }',
        { i: { checkInId: ca.id, body: 'Nice visit!' } }, b.token,
      );
      assertEqual(cm.addComment.checkIn.commentCount, 1, 'commentCount');
      ctx.p4.commentId = cm.addComment.comment.id;
      const own = await gqlOk(
        'mutation($i: AddCommentInput!) { addComment(input: $i) { comment { id } } }',
        { i: { checkInId: ca.id, body: 'Thanks for the visit' } }, a.token,
      );
      assert(own.addComment.comment.id, 'the own comment of A was not created');
      const list = await gqlOk(
        'query($id: ID!) { comments(checkInId: $id) { edges { node { id body author { id } viewerCanDelete } } } }', { id: ca.id }, b.token,
      );
      assertEqual(
        JSON.stringify(list.comments.edges.map((e) => e.node.body)),
        JSON.stringify(['Nice visit!', 'Thanks for the visit']), 'comments oldest first',
      );
      const read = await gqlOk(`query($id: ID!) { checkIn(id: $id) { ${CHECKIN} } }`, { id: ca.id }, a.token);
      assertEqual(read.checkIn.likeCount, 1, 'likeCount read by A');
      assertEqual(read.checkIn.commentCount, 2, 'commentCount read by A');
      assertEqual(read.checkIn.viewerHasLiked, false, 'viewerHasLiked for A');
      const bn = await gqlOk(NOTES, {}, b.token);
      assertEqual(bn.notifications.edges.length, 0, 'B must have no notification (own actions, A own comment)');
    },
  },
  {
    name: 'notifications of A: newest first, unread count, markAllNotificationsRead; none for A own comment',
    async run(ctx) {
      const { a, b, c, ca } = ctx.p4;
      const n = await gqlOk(NOTES, {}, a.token);
      assertTypesWithAwards(
        n, ['CHECKIN_COMMENTED', 'CHECKIN_LIKED', 'FOLLOW_REQUEST_ACCEPTED', 'NEW_FOLLOWER'], 'A notification types, newest first',
      );
      assertEqual(n.unreadNotificationCount, 8, 'unreadNotificationCount (four social, four award notifications)');
      const [commented, liked, accepted] = n.notifications.edges.map((e) => e.node);
      assertEqual(commented.actor.id, b.id, 'CHECKIN_COMMENTED actor');
      assertEqual(commented.checkIn.id, ca.id, 'CHECKIN_COMMENTED check-in');
      assertEqual(commented.comment.id, ctx.p4.commentId, 'CHECKIN_COMMENTED comment');
      assertEqual(commented.target, 'CHECKIN', 'CHECKIN_COMMENTED target');
      assertEqual(liked.actor.id, b.id, 'CHECKIN_LIKED actor');
      assertEqual(accepted.actor.id, c.id, 'FOLLOW_REQUEST_ACCEPTED actor');
      assert(n.notifications.edges.every((e) => e.node.isRead === false), 'a new notification is already read');
      const m = await gqlOk('mutation { markAllNotificationsRead { unreadCount } }', {}, a.token);
      assertEqual(m.markAllNotificationsRead.unreadCount, 0, 'unreadCount after markAll');
      const after = await gqlOk(NOTES, {}, a.token);
      assertEqual(after.unreadNotificationCount, 0, 'unreadNotificationCount after markAll');
      assert(after.notifications.edges.every((e) => e.node.isRead), 'a notification is still unread after markAll');
    },
  },
  {
    name: 'search: searchUsers finds B by a Turkish-folded or upper-case name; searchCities finds Istanbul',
    async run(ctx) {
      const { a, b } = ctx.p4;
      const tag = b.lastName.slice(1);
      const q = 'query($t: String!) { searchUsers(text: $t) { edges { node { id username viewerRelationship } } } }';
      for (const text of [`isil c${tag}`, `IŞIL Ç${tag.toUpperCase()}`, `ışıl ç${tag}`]) {
        const d = await gqlOk(q, { t: text }, a.token);
        const hit = d.searchUsers.edges.find((e) => e.node.id === b.id);
        assert(hit, `searchUsers("${text}") did not find B`);
        assertEqual(hit.node.viewerRelationship, 'NONE', 'search row relationship (A does not follow B)');
        assert(!d.searchUsers.edges.some((e) => e.node.id === a.id), 'the viewer appears in own search');
      }
      const byName = await gqlOk(q, { t: b.username.toUpperCase() }, a.token);
      assert(byName.searchUsers.edges.some((e) => e.node.id === b.id), 'searchUsers by upper-case username did not find B');
      const cities = await gqlOk(
        'query($t: String!) { searchCities(text: $t) { edges { node { code name countryCode } } } }', { t: 'ISTANBUL' }, a.token,
      );
      assert(cities.searchCities.edges.some((e) => e.node.code === '34'), 'searchCities did not return Istanbul (34)');
    },
  },
  {
    name: 'reportContent: B reports A check-in; the repeat answers alreadyReported true',
    async run(ctx) {
      const { b, ca } = ctx.p4;
      const R = 'mutation($i: ReportContentInput!) { reportContent(input: $i) { reportId status alreadyReported } }';
      const input = { targetType: 'CHECKIN', targetId: ca.id, reason: 'SPAM' };
      const first = await gqlOk(R, { i: input }, b.token);
      assertEqual(first.reportContent.alreadyReported, false, 'first report alreadyReported');
      assertEqual(first.reportContent.status, 'OPEN', 'report status');
      const second = await gqlOk(R, { i: input }, b.token);
      assertEqual(second.reportContent.alreadyReported, true, 'second report alreadyReported');
      assertEqual(second.reportContent.reportId, first.reportContent.reportId, 'the repeat returns the same report');
    },
  },
  {
    name: 'blockUser: A blocks B; B no longer sees A anywhere, unblockUser answers like an unknown id (D-066)',
    async run(ctx) {
      const { a, b, ca } = ctx.p4;
      const blk = await gqlOk(
        'mutation($u: ID!) { blockUser(input: { userId: $u }) { userId isBlocked } }', { u: b.id }, a.token,
      );
      assertEqual(blk.blockUser.isBlocked, true, 'isBlocked');
      const seen = await gql(USER_Q, { u: a.id }, b.token);
      assertEqual(seen.code, 'NOT_FOUND', 'user(A) as B after the block');
      const one = await gql('query($id: ID!) { checkIn(id: $id) { id } }', { id: ca.id }, b.token);
      assertEqual(one.code, 'NOT_FOUND', 'checkIn(A) as B after the block');
      assert(!(await feedIds(b)).includes(ca.id), 'the A check-in is still in the feed of B after the block');
      const list = await gqlOk('query { blockedUsers { edges { node { id username } } } }', {}, a.token);
      assertEqual(JSON.stringify(list.blockedUsers.edges.map((e) => e.node.id)), JSON.stringify([b.id]), 'blockedUsers of A');
      const U = 'mutation($u: ID!) { unblockUser(input: { userId: $u }) { userId isBlocked } }';
      const viaBlocked = await gql(U, { u: a.id }, b.token);
      const unknown = await gql(U, { u: randomUUID() }, b.token);
      assertEqual(viaBlocked.code, 'NOT_FOUND', 'unblockUser(A) as the blocked B');
      assertEqual(unknown.code, 'NOT_FOUND', 'unblockUser(unknown id)');
      assertEqual(viaBlocked.errors[0].message, unknown.errors[0].message, 'the two unblockUser errors must read the same');
      const search = await gqlOk(
        'query($t: String!) { searchUsers(text: $t) { edges { node { id } } } }', { t: a.username }, b.token,
      );
      assert(!search.searchUsers.edges.some((e) => e.node.id === a.id), 'A is searchable by B after the block');
    },
  },
  {
    name: 'unblockUser: A unblocks B; visibility is restored (follows are not) and B can follow again',
    async run(ctx) {
      const { a, b, ca } = ctx.p4;
      const u = await gqlOk(
        'mutation($u: ID!) { unblockUser(input: { userId: $u }) { isBlocked } }', { u: b.id }, a.token,
      );
      assertEqual(u.unblockUser.isBlocked, false, 'isBlocked after unblock');
      const list = await gqlOk('query { blockedUsers { edges { node { id } } } }', {}, a.token);
      assertEqual(list.blockedUsers.edges.length, 0, 'blockedUsers after unblock');
      const seen = await gqlOk(USER_Q, { u: a.id }, b.token);
      assertEqual(seen.user.viewerRelationship, 'NONE', 'the follow is not restored');
      const one = await gqlOk('query($id: ID!) { checkIn(id: $id) { id } }', { id: ca.id }, b.token);
      assertEqual(one.checkIn.id, ca.id, 'checkIn(A) as B after the unblock');
      assert(!(await feedIds(b)).includes(ca.id), 'the feed of B must not show A before B follows again');
      await gqlOk(FOLLOW, { u: a.id }, b.token);
      assert((await feedIds(b)).includes(ca.id), 'the feed of B lacks the A check-in after following again');
    },
  },
  {
    name: 'phase 4 cleanup: the check-ins of A and C are deleted and the feed empties',
    async run(ctx) {
      const { a, c, ca, cc } = ctx.p4;
      for (const [u, ci] of [[a, ca], [c, cc]]) {
        const d = await gqlOk(
          'mutation($i: DeleteCheckInInput!) { deleteCheckIn(input: $i) { success } }', { i: { checkInId: ci.id } }, u.token,
        );
        assertEqual(d.deleteCheckIn.success, true, 'deleteCheckIn success');
      }
      assertEqual((await feedIds(a)).length, 0, 'feed of A after deleting both check-ins');
    },
  },
];
