// Phase 10 journey (the throwaway backend, a database that only this stage uses): the development clock control, the creation of a badge
// and a challenge through the admin API with their effect on a check-in (ADM-9), and a month rollover with the monthly close (BR-11,
// D-083): the winners, the archive, the winner badges and notifications, the new month starting at zero, the new month's challenge
// instances and a late action. The month is not the real one: the stage first sets the clock to the 10th of the current month at noon in
// Istanbul, so nothing depends on the time of day or on a month boundary falling inside the run, and the jump is always to the start of
// the next month plus the grace period.
import { randomUUID } from 'node:crypto';
import {
  assert, assertEqual, gql, gqlOk, signUp, signIn, adminSession, devClock, rest, tinyPng, uploadMedia,
} from './lib.mjs';
import { LANDMARKS } from './gamification-model.mjs';

// Europe/Istanbul has been UTC+3 all year since 2016, so the month boundaries are plain arithmetic.
const ISTANBUL_MS = 3 * 3600 * 1000;
const GRACE_MS = 5 * 60 * 1000; // gezgin.leaderboard.close-grace, default PT5M
const monthStart = ({ y, m }) => Date.UTC(y, m, 1) - ISTANBUL_MS;
const monthOf = (ms) => {
  const d = new Date(ms + ISTANBUL_MS);
  return { y: d.getUTCFullYear(), m: d.getUTCMonth() };
};
const nextMonth = ({ y, m }) => (m === 11 ? { y: y + 1, m: 0 } : { y, m: m + 1 });
const keyOf = ({ y, m }) => `${y}-${String(m + 1).padStart(2, '0')}`;
const iso = (ms) => new Date(ms).toISOString();

const at = (l) => ({ latitude: l.latitude, longitude: l.longitude, accuracyMeters: 10 });
const SULTANAHMET = at(LANDMARKS.SULTANAHMET);
const AYASOFYA = at(LANDMARKS.AYASOFYA);
const GALATA = at(LANDMARKS.GALATA);
const TOPKAPI = at(LANDMARKS.TOPKAPI);
const ANITKABIR = { latitude: 39.925, longitude: 32.8369, accuracyMeters: 10 };

const CREATE = `mutation($i: CreateCheckInInput!) { createCheckIn(input: $i) { scoringEligible points { total lines { reason amount } }
  newBadges { code } completedChallenges { id title rewardPoints } checkIn { id } } }`;
const STATS = 'query($u: ID!) { userStatistics(userId: $u) { totalPoints monthlyPoints month badgesEarned challengesCompleted totalCheckIns } }';
const BOARD = `query($p: LeaderboardPeriod!) { leaderboard(audience: GLOBAL, period: $p, first: 50) { month
  edges { node { rank points user { id } } } viewer { isRanked rank points } } }`;
const MONTHLY_BADGES = 'query($u: ID!) { badgeCollection(userId: $u) { monthlyBadges { isEarned month badge { id code group } } earnedCount } }';
const NOTES = 'query { notifications(first: 50) { edges { node { type month badge { code } } } } unreadNotificationCount }';

async function placeId(token, name) {
  const d = await gqlOk('query($t: String!) { searchPlaces(text: $t) { place { id name } } }', { t: name }, token);
  const hit = d.searchPlaces.find((r) => r.place.name === name);
  assert(hit, `searchPlaces did not find ${name}`);
  return hit.place.id;
}

async function checkIn(user, placeName, position, { photo = false, caption = placeName } = {}) {
  const input = { clientRequestId: randomUUID(), placeId: await placeId(user.token, placeName), position, caption };
  if (photo) {
    const up = await uploadMedia(tinyPng(), user.token);
    assertEqual(up.status, 201, 'photo upload');
    input.mediaIds = [up.body.id];
  }
  const d = await gqlOk(CREATE, { i: input }, user.token);
  return d.createCheckIn;
}

async function renewTokens(p) {
  for (const key of ['a', 'b', 'c', 'd', 'e']) Object.assign(p[key], await signIn(p[key].username, p[key].password, 'api-smoke p10 again'));
  p.admin = await adminSession();
}

export const steps = [
  {
    name: 'phase 10: the clock control needs an administrator token (401, 403, 200), reports its state and is set to the 10th of the month at noon',
    async run(ctx) {
      const p = (ctx.p10 = {});
      const user = await signUp('Ugur', 'Ordinary', { label: 'api-smoke p10 user' });
      const admin = await adminSession();
      for (const [method, path, body] of [['GET', '/dev/clock'], ['POST', '/dev/clock', { reset: true }], ['POST', '/dev/jobs/run']]) {
        assertEqual((await rest(method, path, null, body)).status, 401, `${method} ${path} without a token`);
        assertEqual((await rest(method, path, 'not-a-token', body)).status, 401, `${method} ${path} with a bad token`);
        assertEqual((await rest(method, path, user.token, body)).status, 403, `${method} ${path} as an ordinary user`);
        assertEqual((await rest(method, path, admin.token, body)).status, 200, `${method} ${path} as the administrator`);
      }
      const state = await devClock.get(admin.token);
      assertEqual(state.offsetSeconds, 0, 'the clock starts at the system time');
      assertEqual(state.now, state.realNow, 'now equals the system time without an offset');
      assertEqual((await rest('POST', '/dev/clock', admin.token, {})).status, 400, 'an empty body');
      assertEqual((await rest('POST', '/dev/clock', admin.token, { instant: 'yesterday' })).status, 400, 'a bad instant');
      assertEqual((await rest('POST', '/dev/clock', admin.token, { instant: '2030-01-01T00:00:00Z', reset: true })).status, 400, 'two fields');
      assertEqual((await devClock.get(admin.token)).offsetSeconds, 0, 'a refused request changes nothing');

      const real = Date.parse(state.realNow);
      p.m0 = monthOf(real);
      p.start = monthStart(p.m0) + 9 * 24 * 3600 * 1000 + 9 * 3600 * 1000; // the 10th, 12:00 Istanbul
      const set = await devClock.set(admin.token, iso(p.start));
      assert(Math.abs(Date.parse(set.now) - p.start) < 5000, 'the clock was set to the 10th at noon');
      assert(Math.abs(set.offsetSeconds - (p.start - Date.parse(set.realNow)) / 1000) <= 2, 'offsetSeconds is the difference to the system time');
      assertEqual((await gqlOk('{ appInfo { serverTime } }')).appInfo.serverTime.slice(0, 13), iso(p.start).slice(0, 13), 'appInfo.serverTime follows the development clock');
      // A token issued before the move may have been issued "in the future" or expired by now; every account signs in again.
      p.admin = await adminSession();
    },
  },
  {
    name: 'phase 10: ADM-9, a badge and a challenge created through the admin API take effect on the next check-in (no release)',
    async run(ctx) {
      const p = ctx.p10;
      p.a = await signUp('Ada', 'Alpha', { label: 'api-smoke p10 a' });
      p.b = await signUp('Bora', 'Beta', { label: 'api-smoke p10 b' });
      p.c = await signUp('Ceren', 'Gamma', { label: 'api-smoke p10 c' });
      p.d = await signUp('Deniz', 'Delta', { label: 'api-smoke p10 d' });
      p.e = await signUp('Emre', 'Epsilon', { label: 'api-smoke p10 e' });
      const adm = (query, variables) => gqlOk(query, variables, p.admin.token);
      const code = `SMK_${Date.now().toString(36).toUpperCase()}`;
      const badge = (await adm(
        'mutation($i: AdminCreateBadgeInput!) { adminCreateBadge(input: $i) { id code effectiveRewardPoints inCollection active sortOrder } }',
        { i: { code, group: 'ACHIEVEMENT', rule: { type: 'PHOTO_CHECKINS', params: { n: 1 } }, rewardPoints: 60, nameTr: 'Smoke Rozeti', nameEn: 'Smoke Badge', descriptionTr: 'İlk fotoğraflı check-in.', descriptionEn: 'The first photo check-in.' } },
      )).adminCreateBadge;
      assertEqual(badge.effectiveRewardPoints, 60, 'the reward override');
      assertEqual(badge.active, true, 'active at once');
      const template = (await adm(
        'mutation($i: AdminCreateChallengeTemplateInput!) { adminCreateChallengeTemplate(input: $i) { id code recurrence active } }',
        { i: { code: `${code}_C`, rule: { type: 'TOTAL_CHECKINS', target: 1 }, rewardPoints: 25, nameTr: 'Smoke Görevi', nameEn: 'Smoke Challenge' } },
      )).adminCreateChallengeTemplate;
      assertEqual(template.recurrence, 'MONTHLY', 'MONTHLY by default');
      const instances = (await adm('query($t: ID) { adminChallenges(templateId: $t, first: 5) { edges { node { periodKey startsAt endsAt rewardPoints target } } } }', { t: template.id })).adminChallenges.edges;
      assertEqual(instances.length, 1, 'an active monthly template gets its instance of the current month at once');
      assertEqual(instances[0].node.periodKey, keyOf(p.m0), 'the period of the instance is the month of the development clock');
      assertEqual(instances[0].node.startsAt, iso(monthStart(p.m0)), 'the instance starts at the first of the month, Istanbul time');
      assertEqual(instances[0].node.endsAt, iso(monthStart(nextMonth(p.m0))), 'and ends at the first of the next month');

      // A's first check-in (photo) at Sultanahmet: 180 base + 3 seeded badges (150) + BADGE_COMPLETION (150) = 480 (Phase 5), plus the new
      // badge (60) and the new challenge (25).
      const first = await checkIn(p.a, 'Sultanahmet Camii', SULTANAHMET, { photo: true });
      p.aTotal = first.points.total;
      assertEqual(first.newBadges.map((b) => b.code).includes(code), true, 'the new badge is earned by the next check-in');
      assertEqual(first.newBadges.length, 4, 'four badges: three seeded and the new one');
      assertEqual(first.completedChallenges.map((c) => c.title).filter((t) => t.startsWith('Smoke')).length, 1, 'the new challenge is completed by the next check-in');
      assertEqual(first.completedChallenges.find((c) => c.title.startsWith('Smoke')).rewardPoints, 25, 'the reward of the new challenge');
      assertEqual(first.points.total, 480 + 60 + 25, 'points of the first check-in: 480 as in Phase 5 plus the new badge and challenge');
      assertEqual(first.points.lines.filter((l) => l.reason === 'BADGE_STANDARD').map((l) => l.amount).join(','), '210', 'one BADGE_STANDARD line: three seeded badges (150) and the new one (60)');
      const history = (await gqlOk('{ pointHistory(first: 50) { totalPoints monthlyPoints } }', {}, p.a.token)).pointHistory;
      assertEqual(history.totalPoints, 565, 'totalPoints in the ledger');
      assertEqual(history.monthlyPoints, 565, 'monthlyPoints in the ledger');
      const collection = (await gqlOk('query($u: ID!) { badgeCollection(userId: $u) { badges { isEarned badge { code } } earnedCount totalCount } }', { u: p.a.id }, p.a.token)).badgeCollection;
      assertEqual(collection.totalCount, 51, 'the collection has the 50 seeded badges and the new one');
      assertEqual(collection.earnedCount, 4, 'four earned');

      // Switched off again: the inactive badge is not evaluated any more. The template only stops generating instances; the instance of the
      // month that exists keeps counting (BR-9.1: instances keep their snapshot), so every check-in of the month still completes it.
      await adm('mutation($i: AdminUpdateBadgeInput!) { adminUpdateBadge(input: $i) { id active } }', { i: { id: badge.id, active: false } });
      await adm('mutation($i: AdminUpdateChallengeTemplateInput!) { adminUpdateChallengeTemplate(input: $i) { id active } }', { i: { id: template.id, active: false } });
      const second = await checkIn(p.b, 'Sultanahmet Camii', SULTANAHMET, { photo: true });
      p.bTotal = second.points.total;
      assertEqual(second.newBadges.map((b) => b.code).includes(code), false, 'an inactive badge is not earned');
      assertEqual(second.completedChallenges.filter((c) => c.title.startsWith('Smoke')).length, 1, 'the running instance of an inactive template still completes (BR-9.1)');
      assertEqual(second.points.total, 480 + 25, 'B earns the 480 of Phase 5 and the 25 of the running instance');
      p.badgeCode = code;
    },
  },
  {
    name: 'phase 10: C, D and E check in after B (500 each: 475 without a photo, plus the running instance); A, B, C, D, E are ranked, ties broken by the earlier last change (BR-10.4)',
    async run(ctx) {
      const p = ctx.p10;
      const c = await checkIn(p.c, 'Sultanahmet Camii', SULTANAHMET);
      const d = await checkIn(p.d, 'Ayasofya', AYASOFYA);
      const e = await checkIn(p.e, 'Anıtkabir', ANITKABIR);
      p.dCheckIn = d.checkIn.id;
      for (const [name, r] of [['C', c], ['D', d], ['E', e]]) assertEqual(r.points.total, 475 + 25, `${name} first check-in without a photo`);
      const board = (await gqlOk(BOARD, { p: 'THIS_MONTH' }, p.a.token)).leaderboard;
      assertEqual(board.month, keyOf(p.m0), 'the month of the leaderboard');
      const mine = board.edges.filter((x) => [p.a, p.b, p.c, p.d, p.e].some((u) => u.id === x.node.user.id));
      assertEqual(JSON.stringify(mine.map((x) => x.node.user.id)), JSON.stringify([p.a, p.b, p.c, p.d, p.e].map((u) => u.id)), 'the live order: A, B, then the 500 tie in check-in order');
      assertEqual(JSON.stringify(mine.map((x) => x.node.points)), JSON.stringify([565, 505, 500, 500, 500]), 'the live points');
      assertEqual(board.edges.length, 5, 'the throwaway database ranks exactly these five users');
      assertEqual(JSON.stringify(board.edges.map((x) => x.node.rank)), JSON.stringify([1, 2, 3, 4, 5]), 'consecutive ranks');
      const closed = (await gqlOk('{ adminClosedMonths { month } }', {}, p.admin.token)).adminClosedMonths;
      assertEqual(closed.length, 0, 'no month is closed yet');
    },
  },
  {
    name: 'phase 10: the clock is moved to the first of the next month plus two minutes (inside the grace): the old tokens expire, the new month has its instances, nothing is closed',
    async run(ctx) {
      const p = ctx.p10;
      const m1 = nextMonth(p.m0);
      const inGrace = monthStart(m1) + 2 * 60 * 1000;
      const oldToken = p.a.token;
      await gqlOk('{ me { id } }', {}, oldToken);
      const set = await devClock.set(p.admin.token, iso(inGrace));
      assert(Math.abs(Date.parse(set.now) - inGrace) < 5000, 'the clock moved');
      assertEqual((await gql('{ me { id } }', {}, oldToken)).code, 'UNAUTHENTICATED', 'the access token of before the jump has expired');
      assertEqual((await rest('GET', '/dev/clock', p.admin.token)).status, 401, 'so has the administrator token');
      await renewTokens(p);
      assertEqual((await gqlOk('{ me { id } }', {}, p.a.token)).me.id, p.a.id, 'signing in again works');

      const run = await devClock.runJobs(p.admin.token);
      assertEqual(run.closedMonths.length, 0, 'the month is over but the grace period has not passed: nothing is closed');
      assertEqual(run.challengeInstancesCreated, 12, 'the twelve seeded templates get their instances of the new month (the new template is inactive)');
      assertEqual((await devClock.runJobs(p.admin.token)).challengeInstancesCreated, 0, 'the generation is idempotent');
      assertEqual((await gqlOk('{ adminClosedMonths { month } }', {}, p.admin.token)).adminClosedMonths.length, 0, 'still nothing closed');
      const active = (await gqlOk('{ challenges(section: ACTIVE, first: 50) { edges { node { id title current target periodMonth startsAt } } } }', {}, p.a.token)).challenges.edges.map((e) => e.node);
      assertEqual(active.length, 12, 'twelve active challenges in the new month');
      assert(active.every((c) => c.periodMonth === keyOf(m1) && c.current === 0 && c.startsAt === iso(monthStart(m1))), 'every one is of the new month with progress 0');
    },
  },
  {
    name: 'phase 10: past the grace period the monthly close finalizes the old month: archive, winner badges and MONTHLY_CHAMPION notifications (BR-11, D-083)',
    async run(ctx) {
      const p = ctx.p10;
      const m0 = keyOf(p.m0);
      const due = monthStart(nextMonth(p.m0)) + GRACE_MS + 60 * 1000;
      await devClock.set(p.admin.token, iso(due));
      await renewTokens(p);
      const run = await devClock.runJobs(p.admin.token);
      assertEqual(JSON.stringify(run.closedMonths), JSON.stringify([m0]), 'the old month is closed');
      assertEqual(run.challengeInstancesCreated, 0, 'no instances left to create');
      assertEqual(JSON.stringify((await devClock.runJobs(p.admin.token)).closedMonths), '[]', 'a second run closes nothing (BR-11.3)');

      const adm = (q, v) => gqlOk(q, v, p.admin.token);
      const closed = (await adm('{ adminClosedMonths { month finalizedAt rankedUsers } }')).adminClosedMonths;
      assertEqual(closed.length, 1, 'one closed month');
      assertEqual(closed[0].month, m0, 'its key');
      assertEqual(closed[0].rankedUsers, 5, 'five ranked users');
      assert(Math.abs(Date.parse(closed[0].finalizedAt) - due) < 60 * 1000, 'finalizedAt is the time of the development clock');
      const archive = (await adm(
        'query($m: String!) { adminMonthlyLeaderboard(month: $m) { month { month rankedUsers } edges { cursor node { rank userId username points } } pageInfo { hasNextPage } } }', { m: m0 },
      )).adminMonthlyLeaderboard;
      assertEqual(JSON.stringify(archive.edges.map((e) => e.node.userId)), JSON.stringify([p.a, p.b, p.c, p.d, p.e].map((u) => u.id)), 'the frozen order');
      assertEqual(JSON.stringify(archive.edges.map((e) => e.node.rank)), JSON.stringify([1, 2, 3, 4, 5]), 'frozen ranks');
      assertEqual(JSON.stringify(archive.edges.map((e) => e.node.points)), JSON.stringify([565, 505, 500, 500, 500]), 'frozen points');
      assertEqual(archive.edges[0].node.username, p.a.username, 'frozen usernames');
      assertEqual(archive.pageInfo.hasNextPage, false, 'one page');
      const page = (await adm('query($m: String!) { adminMonthlyLeaderboard(month: $m, first: 2) { edges { cursor node { rank } } pageInfo { hasNextPage endCursor } } }', { m: m0 })).adminMonthlyLeaderboard;
      assertEqual(page.pageInfo.hasNextPage, true, 'the archive pages');
      const rest2 = (await adm('query($m: String!, $c: String) { adminMonthlyLeaderboard(month: $m, first: 10, after: $c) { edges { node { rank } } } }', { m: m0, c: page.pageInfo.endCursor })).adminMonthlyLeaderboard.edges;
      assertEqual(JSON.stringify(rest2.map((e) => e.node.rank)), JSON.stringify([3, 4, 5]), 'the second page continues after the cursor');

      // Winners: A, B and C hold a winner badge and a MONTHLY_CHAMPION notification of the old month; D and E hold none.
      const winnerBadgeIds = [];
      for (const [user, won] of [[p.a, true], [p.b, true], [p.c, true], [p.d, false], [p.e, false]]) {
        const col = (await gqlOk(MONTHLY_BADGES, { u: user.id }, user.token)).badgeCollection;
        const earned = col.monthlyBadges.filter((x) => x.isEarned);
        assertEqual(earned.length, won ? 1 : 0, `${user.firstName}: winner badges of ${m0}`);
        if (won) {
          assertEqual(earned[0].month, m0, 'the winner badge names the month');
          assertEqual(earned[0].badge.group, 'MONTHLY', 'the group');
          winnerBadgeIds.push(earned[0].badge.id);
        }
        const notes = (await gqlOk(NOTES, {}, user.token)).notifications.edges.map((e) => e.node).filter((n) => n.type === 'MONTHLY_CHAMPION');
        assertEqual(notes.length, won ? 1 : 0, `${user.firstName}: MONTHLY_CHAMPION notifications`);
        if (won) assertEqual(notes[0].month, m0, 'the notification names the month');
        // Three seeded badges each; the new badge of A is switched off, which took it out of the counter (D-086), and a winner badge never counts.
        assertEqual(col.earnedCount, 3, `${user.firstName}: the ordinary badge count is not changed by a winner badge`);
      }
      assertEqual(new Set(winnerBadgeIds).size, 3, 'ranks 1, 2 and 3 get three different badges');
      const ranks = (await adm('{ adminBadges { code group earnedCount } }')).adminBadges.filter((b) => b.group === 'MONTHLY' && b.earnedCount > 0);
      assertEqual(ranks.length, 3, 'three monthly badges were earned once each');
      assert(ranks.every((b) => b.earnedCount === 1), 'once each');
    },
  },
  {
    name: 'phase 10: the new month starts at 0 while the totals remain; the old month is archived; a late action (deleting a check-in of the closed month) leaves the archive alone (BR-6.4, D-083)',
    async run(ctx) {
      const p = ctx.p10;
      const m1 = keyOf(nextMonth(p.m0));
      for (const u of [p.a, p.b, p.c, p.d, p.e]) {
        const s = (await gqlOk(STATS, { u: u.id }, u.token)).userStatistics;
        assertEqual(s.month, m1, `${u.firstName}: the statistics month is the new one`);
        assertEqual(s.monthlyPoints, 0, `${u.firstName}: the new month starts at 0`);
      }
      assertEqual((await gqlOk(STATS, { u: p.a.id }, p.a.token)).userStatistics.totalPoints, 565, 'A keeps the total');
      const allTime = (await gqlOk(BOARD, { p: 'ALL_TIME' }, p.a.token)).leaderboard;
      assertEqual(JSON.stringify(allTime.edges.map((x) => x.node.points)), JSON.stringify([565, 505, 500, 500, 500]), 'ALL_TIME keeps every total');
      const month = (await gqlOk(BOARD, { p: 'THIS_MONTH' }, p.a.token)).leaderboard;
      assertEqual(month.month, m1, 'the leaderboard shows the new month');
      assertEqual(month.edges.length, 0, 'nobody has points in the new month');
      assertEqual(month.viewer.isRanked, false, 'the viewer is not ranked at 0');
      assertEqual(month.viewer.points, 0, 'viewer points');
      const done = (await gqlOk('{ challenges(section: COMPLETED, first: 50) { edges { node { title status periodMonth } } } }', {}, p.a.token)).challenges.edges.map((e) => e.node);
      assertEqual(done.length, 2, 'the two completed challenges of the old month stay completed');
      const past = (await gqlOk('{ challenges(section: PAST, first: 50) { edges { node { title status periodMonth } } } }', {}, p.a.token)).challenges.edges.map((e) => e.node);
      assert(past.length >= 11 && past.every((c) => c.periodMonth === keyOf(p.m0)), `PAST holds the unfinished challenges of the old month (${past.length})`);

      // The late action: D deletes the check-in of the closed month. The points are reversed in the ledger (total), the archive and
      // the winner badges stay, and the new month is not touched.
      const before = (await gqlOk(STATS, { u: p.d.id }, p.d.token)).userStatistics;
      assertEqual(before.totalPoints, 500, 'D total before');
      const del = await gqlOk('mutation($i: ID!) { deleteCheckIn(input: { checkInId: $i }) { success } }', { i: p.dCheckIn }, p.d.token);
      assertEqual(del.deleteCheckIn.success, true, 'deleteCheckIn');
      const after = (await gqlOk(STATS, { u: p.d.id }, p.d.token)).userStatistics;
      assertEqual(after.totalPoints, 325, 'the reversal lowers the total by the 175 of the check-in; badge and challenge rewards stay (BR-6.5, BR-6.6)');
      assertEqual(after.monthlyPoints, 0, 'the new month is not touched by a reversal of the old one (D-083)');
      const history = (await gqlOk('{ pointHistory(first: 50) { edges { node { reason amount month } } } }', {}, p.d.token)).pointHistory.edges.map((e) => e.node);
      const reversals = history.filter((h) => h.reason === 'REVERSAL');
      assert(reversals.length >= 1 && reversals.every((h) => h.amount < 0), 'REVERSAL lines');
      const archive = (await gqlOk('query($m: String!) { adminMonthlyLeaderboard(month: $m) { edges { node { rank userId points } } } }', { m: keyOf(p.m0) }, p.admin.token)).adminMonthlyLeaderboard.edges;
      assertEqual(archive[3].node.userId, p.d.id, 'D is still rank 4 in the archive');
      assertEqual(archive[3].node.points, 500, 'with the frozen 500');
      assertEqual((await gqlOk('{ adminClosedMonths { month rankedUsers } }', {}, p.admin.token)).adminClosedMonths[0].rankedUsers, 5, 'the closed month is unchanged');
    },
  },
  {
    name: 'phase 10: a check-in in the new month scores for the new month only; the archive stays frozen; the clock is reset',
    async run(ctx) {
      const p = ctx.p10;
      const m1 = keyOf(nextMonth(p.m0));
      const second = await checkIn(p.c, 'Topkapı Sarayı', TOPKAPI);
      assert(second.points.total > 0, 'the check-in scores');
      const s = (await gqlOk(STATS, { u: p.c.id }, p.c.token)).userStatistics;
      assertEqual(s.monthlyPoints, second.points.total, 'monthlyPoints are exactly the points of the new month');
      assertEqual(s.totalPoints, 500 + second.points.total, 'the total adds up');
      const board = (await gqlOk(BOARD, { p: 'THIS_MONTH' }, p.c.token)).leaderboard;
      assertEqual(board.month, m1, 'the new month');
      assertEqual(board.edges.length, 1, 'only C is ranked in the new month');
      assertEqual(board.viewer.rank, 1, 'C is first');
      assertEqual(board.viewer.points, second.points.total, 'viewer points');
      const archive = (await gqlOk('query($m: String!) { adminMonthlyLeaderboard(month: $m) { edges { node { points } } } }', { m: keyOf(p.m0) }, p.admin.token)).adminMonthlyLeaderboard.edges;
      assertEqual(JSON.stringify(archive.map((e) => e.node.points)), JSON.stringify([565, 505, 500, 500, 500]), 'the archive of the old month is frozen');
      assertEqual((await gqlOk('{ adminClosedMonths { month } }', {}, p.admin.token)).adminClosedMonths.length, 1, 'only the old month is closed');
      assertEqual((await devClock.reset(p.admin.token)).offsetSeconds, 0, 'the clock is reset to the system time');
      assert(GALATA.latitude > 0, 'positions are defined');
    },
  },
];
