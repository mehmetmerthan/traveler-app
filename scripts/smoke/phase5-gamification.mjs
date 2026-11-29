// Phase 5 journey: points, badges, challenges, leaderboards, statistics and the reversal of a deletion
// (docs/architecture/TESTING.md section 1.4). Four fresh users, all checking in at seeded Istanbul landmarks (SEED_CATALOG 3.1):
//   A  the viewer: three check-ins (one inside the same-place cooldown), follows Q and R
//   Q  public, one check-in           R  public, two check-ins          P  private, one check-in (a stranger to A)
// No user has more than two scoring check-ins: the time-of-day challenges need three or more (SEED_CATALOG section 5), so the
// totals do not depend on the hour the smoke runs at. Their progress, which does, is predicted from the check-in times.
// Every expected number comes from gamification-model.mjs (SEED_CATALOG sections 2, 3 and 5); the module is independent of the
// data of earlier runs: users are fresh, FRIENDS lists contain only these users, GLOBAL is read page by page.
import { randomUUID } from 'node:crypto';
import {
  assert, assertEqual, gql, gqlOk, waitForMailCode, tinyPng, uploadMedia, uniqueIdentity,
} from './lib.mjs';
import {
  CATALOG_ORDER, FIRST_STEP_BADGE, Journey, LANDMARKS, RESULT_FIELDS, TEMPLATES, appParts, assertResult, templateOf,
} from './gamification-model.mjs';

const POSITION_ACCURACY = 12;
const PAGE = 50;
const MAX_GLOBAL_PAGES = 400;

const same = (a, b, what) => assertEqual(JSON.stringify(a), JSON.stringify(b), what);
const sortedEntries = (o) => Object.entries(o).sort((a, b) => (a[0] < b[0] ? -1 : 1));

async function signUp(ctx, key, firstName) {
  const id = uniqueIdentity();
  await gqlOk(
    'mutation($i: RegisterInput!) { register(input: $i) { email } }',
    { i: { firstName, lastName: 'Gamer', username: id.username, email: id.email, password: id.password, passwordConfirmation: id.password } },
  );
  const code = await waitForMailCode(id.email);
  const d = await gqlOk(
    'mutation($i: VerifyEmailInput!) { verifyEmail(input: $i) { accessToken account { id } } }',
    { i: { email: id.email, code, device: { label: `api-smoke p5 ${key}`, platform: 'ANDROID' } } },
  );
  ctx.p5.u[key] = { ...id, token: d.verifyEmail.accessToken, id: d.verifyEmail.account.id, journey: new Journey(), ins: [] };
}

/** The seeded place of a landmark: the nearest place at its position, which must carry the landmark name. */
async function placeOf(ctx, landmark) {
  const cache = (ctx.p5.places ??= {});
  if (cache[landmark]) return cache[landmark];
  const l = LANDMARKS[landmark];
  const d = await gqlOk(
    'query($p: PositionInput!) { nearbyPlaces(position: $p, limit: 1) { distanceMeters place { id name category { code } provinceCode } } }',
    { p: { latitude: l.latitude, longitude: l.longitude } }, ctx.p5.u.a.token,
  );
  const hit = d.nearbyPlaces[0];
  assert(hit && hit.place.name.includes(l.find), `the nearest place at ${landmark} is ${hit?.place.name}`);
  assertEqual(hit.place.category.code, l.category, `${landmark} category`);
  assertEqual(hit.place.provinceCode, '34', `${landmark} province`);
  cache[landmark] = hit.place;
  return hit.place;
}

/** Creates a check-in at the landmark centre and compares the whole reward part of the result with the model. */
async function checkIn(ctx, who, landmark, photo, caption) {
  const u = ctx.p5.u[who];
  const place = await placeOf(ctx, landmark);
  const l = LANDMARKS[landmark];
  const input = {
    clientRequestId: randomUUID(), placeId: place.id, caption,
    position: { latitude: l.latitude, longitude: l.longitude, accuracyMeters: POSITION_ACCURACY },
  };
  if (photo) {
    const up = await uploadMedia(tinyPng(), u.token);
    assertEqual(up.status, 201, 'photo upload status');
    input.mediaIds = [up.body.id];
  }
  const d = await gqlOk(
    `mutation($i: CreateCheckInInput!) { createCheckIn(input: $i) { scoringEligible ${RESULT_FIELDS} checkIn { id createdAt } } }`,
    { i: input }, u.token,
  );
  const r = d.createCheckIn;
  const expected = u.journey.record(landmark, photo, r.checkIn.createdAt);
  assertEqual(r.scoringEligible, expected.scoring, `${who}/${landmark}: scoringEligible`);
  assertResult(r, expected, `${who} check-in at ${landmark}`);
  u.ins.push({ id: r.checkIn.id, landmark, index: u.journey.checkIns.length - 1 });
  return { result: r, expected };
}

const HISTORY = `query { pointHistory(first: ${PAGE}) { totalPoints monthlyPoints
  pageInfo { hasNextPage }
  edges { node { amount reason reversedReason createdAt month placeName badge { code } challengeTitle } } } }`;

/** The ledger as the viewer reads it: rows as "REASON:amount[:detail]" in the order returned. */
async function history(u) {
  const d = (await gqlOk(HISTORY, {}, u.token)).pointHistory;
  assertEqual(d.pageInfo.hasNextPage, false, 'the whole ledger fits one page');
  const rows = d.edges.map((e) => {
    const n = e.node;
    const detail = n.badge?.code ?? (n.challengeTitle ? templateOf(n.challengeTitle) : null) ?? n.reversedReason;
    return { text: `${n.reason}:${n.amount}${detail ? `:${detail}` : ''}`, month: n.month, node: n };
  });
  return { totalPoints: d.totalPoints, monthlyPoints: d.monthlyPoints, rows };
}

/** The ledger must be the model's groups newest first; the rows of one check-in share a moment, so each group is compared as a set. */
function assertHistoryGroups(h, journey, what) {
  let at = 0;
  const groups = journey.historyGroups();
  for (const group of groups) {
    const got = h.rows.slice(at, at + group.length).map((r) => r.text).sort();
    same(got, [...group].sort(), `${what}: ledger rows ${at} to ${at + group.length}`);
    at += group.length;
  }
  assertEqual(h.rows.length, at, `${what}: number of ledger rows`);
}

const LEADERBOARD = `query($a: LeaderboardAudience!, $p: LeaderboardPeriod!, $after: String) {
  leaderboard(audience: $a, period: $p, first: ${PAGE}, after: $after) { audience period month
    pageInfo { hasNextPage endCursor }
    viewer { isRanked rank points specialBadge { month } }
    edges { node { rank points specialBadge { month } user { id isContentHidden } } } } }`;

const board = async (u, audience, period, after = null) =>
  (await gqlOk(LEADERBOARD, { a: audience, p: period, after }, u.token)).leaderboard;

/** The FRIENDS list of the viewer (a few rows only: the viewer and the people they follow in this module). */
async function friends(u, period) {
  const b = await board(u, 'FRIENDS', period);
  assertEqual(b.pageInfo.hasNextPage, false, 'the FRIENDS list fits one page');
  return b;
}

/** Reads GLOBAL page by page until every wanted user was seen (earlier runs' users may fill the first pages). */
async function globalRows(u, period, wanted) {
  const found = new Map();
  let after = null;
  let previousRank = 0;
  let previousPoints = Infinity;
  let b = null;
  for (let page = 0; page < MAX_GLOBAL_PAGES; page++) {
    b = await board(u, 'GLOBAL', period, after);
    for (const e of b.edges) {
      assertEqual(e.node.rank, previousRank + 1, 'GLOBAL ranks are consecutive over the pages');
      assert(e.node.points <= previousPoints, 'GLOBAL points are not descending');
      previousRank = e.node.rank;
      previousPoints = e.node.points;
      if (wanted.includes(e.node.user.id)) found.set(e.node.user.id, e.node);
    }
    if (found.size === wanted.length || !b.pageInfo.hasNextPage) break;
    after = b.pageInfo.endCursor;
  }
  assertEqual(found.size, wanted.length, 'every smoke user is on the GLOBAL leaderboard');
  return { found, viewer: b.viewer };
}

const STATS = `query($u: ID!) { userStatistics(userId: $u) { totalCheckIns uniquePlaces citiesVisited countriesVisited totalPoints
  monthlyPoints month badgesEarned challengesCompleted longestStreakDays
  mostVisitedPlace { place { id name } visitCount }
  mostVisitedCity { key name provinceCode countryCode visitCount }
  categoryDistribution { category { code } placesCount }
  provinces { visited total visitedCodes } } }`;

const CHALLENGES = `query($s: ChallengeSection!, $after: String) { challenges(section: $s, first: ${PAGE}, after: $after) {
  pageInfo { hasNextPage endCursor }
  edges { node { id title description current target status rewardPoints rewardBadge { id } ruleType unit startsAt endsAt
    completedAt remainingSeconds periodMonth } } } }`;

async function challenges(u, section) {
  const out = [];
  let after = null;
  for (let i = 0; i < 10; i++) {
    const c = (await gqlOk(CHALLENGES, { s: section, after }, u.token)).challenges;
    out.push(...c.edges.map((e) => e.node));
    if (!c.pageInfo.hasNextPage) return out;
    after = c.pageInfo.endCursor;
  }
  return assert(false, 'too many challenge pages');
}

const COLLECTION = `query($u: ID!) { badgeCollection(userId: $u) { earnedCount totalCount isContentHidden hometown { code }
  monthlyBadges { month }
  badges { isEarned earnedAt month progress { current target }
    badge { id code name group tier rewardPoints inCollection description artworkKey } } } }`;

async function currentMonth(u) {
  const b = await board(u, 'FRIENDS', 'THIS_MONTH');
  assert(/^\d{4}-\d{2}$/.test(b.month), `THIS_MONTH names its month: ${b.month}`);
  assertEqual(b.month, appParts(new Date().toISOString()).month, 'THIS_MONTH month is the app time zone month');
  return b.month;
}

/** totalPoints and monthlyPoints must agree in the history, the profile, the statistics and both leaderboard viewer entries. */
async function assertPointsAgree(ctx, who, what) {
  const u = ctx.p5.u[who];
  const month = await currentMonth(u);
  const h = await history(u);
  const total = u.journey.total();
  const monthly = h.rows.filter((r) => r.month === month).reduce((s, r) => s + r.node.amount, 0);
  assertEqual(h.totalPoints, total, `${what}: pointHistory.totalPoints`);
  assertEqual(h.monthlyPoints, monthly, `${what}: pointHistory.monthlyPoints`);
  const profile = await gqlOk('query($u: ID!) { user(id: $u) { totalPoints } }', { u: u.id }, u.token);
  assertEqual(profile.user.totalPoints, total, `${what}: user.totalPoints`);
  const stats = (await gqlOk(STATS, { u: u.id }, u.token)).userStatistics;
  assertEqual(stats.totalPoints, total, `${what}: statistics totalPoints`);
  assertEqual(stats.monthlyPoints, monthly, `${what}: statistics monthlyPoints`);
  assertEqual(stats.month, month, `${what}: statistics month`);
  const all = (await board(u, 'FRIENDS', 'ALL_TIME')).viewer;
  const mon = (await board(u, 'FRIENDS', 'THIS_MONTH')).viewer;
  assertEqual(all.points, total, `${what}: leaderboard ALL_TIME viewer points`);
  assertEqual(mon.points, monthly, `${what}: leaderboard THIS_MONTH viewer points`);
  assertEqual(all.isRanked, total > 0, `${what}: ALL_TIME viewer isRanked`);
  return { total, monthly, month };
}

async function deleteCheckIn(u, entry) {
  const d = await gqlOk(
    'mutation($i: DeleteCheckInInput!) { deleteCheckIn(input: $i) { success user { totalPoints checkInsCount earnedBadgesCount } } }',
    { i: { checkInId: entry.id } }, u.token,
  );
  assertEqual(d.deleteCheckIn.success, true, 'deleteCheckIn success');
  return d.deleteCheckIn.user;
}

/** The expected ACTIVE challenges of a journey as { template: current }, from the model. */
function assertActive(list, expectedProgress, month, what) {
  const seen = {};
  for (const c of list) {
    const code = templateOf(c.title);
    assert(code, `${what}: unknown challenge title ${c.title}`);
    assert(!(code in seen), `${what}: challenge ${code} listed twice`);
    const t = TEMPLATES.find((x) => x.code === code);
    seen[code] = c.current;
    assertEqual(c.status, 'ACTIVE', `${what}: ${code} status`);
    assertEqual(c.target, t.target, `${what}: ${code} target`);
    assertEqual(c.ruleType, t.type, `${what}: ${code} ruleType`);
    assertEqual(c.rewardPoints, t.reward, `${what}: ${code} rewardPoints`);
    assertEqual(c.periodMonth, month, `${what}: ${code} periodMonth`);
    assertEqual(c.completedAt, null, `${what}: ${code} completedAt`);
    assert(c.remainingSeconds > 0 && c.description.length > 0, `${what}: ${code} remainingSeconds or description`);
    assert(c.current >= 0 && c.current < c.target, `${what}: ${code} progress ${c.current} out of range`);
  }
  same(sortedEntries(seen), sortedEntries(expectedProgress), `${what}: ACTIVE challenges and their progress`);
  for (let i = 1; i < list.length; i++) {
    const a = list[i - 1];
    const b = list[i];
    assert(a.endsAt < b.endsAt || (a.endsAt === b.endsAt && a.id > b.id), `${what}: ACTIVE order (endsAt, then id descending)`);
  }
}

const notificationTypes = async (u) =>
  (await gqlOk('query { notifications(first: 50) { edges { node { type } } } unreadNotificationCount }', {}, u.token));

export const steps = [
  {
    name: 'phase 5: register four users (A viewer, Q and R public friends of A, P private stranger) and follow',
    async run(ctx) {
      ctx.p5 = { u: {} };
      await signUp(ctx, 'a', 'Alper');
      await signUp(ctx, 'q', 'Qadir');
      await signUp(ctx, 'r', 'Rana');
      await signUp(ctx, 'p', 'Pelin');
      const { a, q, r, p } = ctx.p5.u;
      assert(new Set([a.id, q.id, r.id, p.id]).size === 4, 'the four users share an id');
      for (const target of [q, r]) {
        const d = await gqlOk('mutation($u: ID!) { follow(input: { userId: $u }) { user { viewerRelationship } } }', { u: target.id }, a.token);
        assertEqual(d.follow.user.viewerRelationship, 'FOLLOWING', 'A follows a public account');
      }
      const priv = await gqlOk('mutation { setProfilePrivacy(input: { isPrivate: true }) { user { isPrivate } } }', {}, p.token);
      assertEqual(priv.setProfilePrivacy.user.isPrivate, true, 'P isPrivate');
    },
  },
  {
    name: 'check-ins of Q, R and P at Istanbul landmarks: points, badges and challenges match SEED_CATALOG exactly',
    async run(ctx) {
      const q1 = await checkIn(ctx, 'q', 'GALATA', false, 'Q at Galata');
      assertEqual(q1.expected.total, 475, 'Q first check-in without photo (175 + 150 + 150)');
      const r1 = await checkIn(ctx, 'r', 'KIZ_KULESI', true, 'R at Kiz Kulesi');
      assertEqual(r1.expected.total, 480, 'R first check-in with photo (180 + 150 + 150)');
      await checkIn(ctx, 'r', 'DOLMABAHCE', false, 'R at Dolmabahce');
      const p1 = await checkIn(ctx, 'p', 'SULTANAHMET', false, 'P at the Blue Mosque');
      assertEqual(p1.expected.total, 475, 'P first check-in without photo');
      assertEqual(ctx.p5.u.q.journey.total(), 475, 'Q total');
      assertEqual(ctx.p5.u.r.journey.total(), 555, 'R total (480 + 75)');
    },
  },
  {
    name: 'check-ins of A: first (photo, 480), second (photo, 80), then the same-place cooldown (nothing)',
    async run(ctx) {
      const a = ctx.p5.u.a;
      const c1 = await checkIn(ctx, 'a', 'SULTANAHMET', true, 'A at the Blue Mosque');
      assertEqual(c1.expected.total, 480, 'A first check-in');
      same(c1.expected.newBadges, ['LM_SULTANAHMET', 'CITY_ISTANBUL', 'ACH_FIRST_STEP'], 'A first check-in badges');
      same(c1.expected.completed, ['BADGE_COMPLETION'], 'A first check-in completes the badge challenge');
      const c2 = await checkIn(ctx, 'a', 'AYASOFYA', true, 'A at Hagia Sophia');
      assertEqual(c2.expected.total, 80, 'A second check-in (10 + 5 + 15 + 50)');
      same(c2.expected.newBadges, ['LM_AYASOFYA'], 'A second check-in badges');
      const c3 = await checkIn(ctx, 'a', 'SULTANAHMET', false, 'A again at the Blue Mosque');
      assertEqual(c3.result.scoringEligible, false, 'the repeat inside 12 hours does not score (BR-3.8)');
      assertEqual(c3.result.points.total, 0, 'the repeat earns 0 points (BR-1.5)');
      assert(c3.result.newBadges.length === 0 && c3.result.completedChallenges.length === 0 && c3.result.challengeProgress.length === 0,
        'the repeat earns no badge and moves no challenge (BR-1.5)');
      assertEqual(a.journey.total(), 560, 'A total points');
    },
  },
  {
    name: 'points: pointHistory (newest first) matches the check-in results; totals agree everywhere (A, Q, R, P)',
    async run(ctx) {
      for (const who of ['a', 'q', 'r', 'p']) {
        const u = ctx.p5.u[who];
        const h = await history(u);
        assertHistoryGroups(h, u.journey, `${who} pointHistory`);
        const times = h.rows.map((r) => r.node.createdAt);
        assert(times.every((t, i) => i === 0 || times[i - 1] >= t), `${who}: pointHistory is not newest first`);
        await assertPointsAgree(ctx, who, who);
      }
      const h = await history(ctx.p5.u.a);
      const row = h.rows.find((r) => r.node.reason === 'CHALLENGE_COMPLETED').node;
      assertEqual(row.amount, 150, 'the challenge completion is in the ledger with its reward');
      assert(h.rows.some((r) => r.node.reason === 'FIRST_VISIT_PLACE' && r.node.placeName), 'FIRST_VISIT_PLACE rows name the place');
      const profile = await gqlOk('query($u: ID!) { user(id: $u) { totalPoints earnedBadgesCount checkInsCount uniquePlacesCount } }',
        { u: ctx.p5.u.p.id }, ctx.p5.u.a.token);
      assertEqual(profile.user.totalPoints, 475, 'the total points of a private user are basic profile (A sees P)');
    },
  },
  {
    name: 'badges: the collection shows the earned landmark and city badges with earnedAt; badge(id) shows the detail',
    async run(ctx) {
      const { a } = ctx.p5.u;
      const d = (await gqlOk(COLLECTION, { u: a.id }, a.token)).badgeCollection;
      assertEqual(d.isContentHidden, false, 'own collection is not hidden');
      assertEqual(d.totalCount, 50, 'totalCount');
      assertEqual(d.badges.length, 50, 'the collection is the complete catalog');
      assertEqual(d.badges[0].badge.code, 'LM_TOPKAPI', 'catalog order starts with the first landmark');
      assertEqual(d.badges[25].badge.code, 'CITY_ISTANBUL', 'catalog order: the city badges follow the 25 landmarks');
      assertEqual(d.badges[37].badge.code, FIRST_STEP_BADGE, 'catalog order: the achievements follow the 12 city badges');
      assertEqual(d.badges[49].badge.code, 'ACH_HISTORY_BUFF', 'catalog order ends with the last achievement');
      const earned = d.badges.filter((b) => b.isEarned);
      same(earned.map((b) => b.badge.code).sort(), [...a.journey.badges].sort(), 'earned badges');
      assertEqual(d.earnedCount, 4, 'earnedCount');
      const user = await gqlOk('query($u: ID!) { user(id: $u) { earnedBadgesCount } }', { u: a.id }, a.token);
      assertEqual(user.user.earnedBadgesCount, 4, 'User.earnedBadgesCount equals the collection count');
      for (const b of earned) {
        assert(b.earnedAt && Date.parse(b.earnedAt) > 0, `${b.badge.code} has no earnedAt`);
        assertEqual(b.progress.current, b.progress.target, `${b.badge.code} earned progress`);
        assertEqual(b.badge.inCollection, true, `${b.badge.code} inCollection`);
        assertEqual(b.badge.rewardPoints, 50, `${b.badge.code} reward (BADGE_STANDARD)`);
      }
      for (const b of d.badges.filter((x) => !x.isEarned)) {
        assertEqual(b.earnedAt, null, `${b.badge.code} locked earnedAt`);
        assert(b.progress.current < b.progress.target, `${b.badge.code} locked progress`);
      }
      const byCode = (code) => d.badges.find((b) => b.badge.code === code);
      same(byCode('ACH_NEW_TRAVELER').progress, { current: 2, target: 10 }, 'ACH_NEW_TRAVELER progress (2 distinct places)');
      same(byCode('ACH_PHOTOGRAPHER').progress, { current: 2, target: 25 }, 'ACH_PHOTOGRAPHER progress (2 photo check-ins)');
      same(byCode('ACH_HISTORY_BUFF').progress, { current: 1, target: 10 }, 'ACH_HISTORY_BUFF progress (Ayasofya)');
      ctx.p5.badgeIds = Object.fromEntries(d.badges.map((b) => [b.badge.code, b.badge.id]));
      ctx.p5.earnedAt = Object.fromEntries(earned.map((b) => [b.badge.code, b.earnedAt]));

      const DETAIL = `query($id: ID!, $u: ID) { badge(id: $id, userId: $u) { isEarned earnedAt isContentHidden progress { current target }
        condition { rule text } relatedPlace { id name } relatedCity { code } badge { code name } } }`;
      const lm = (await gqlOk(DETAIL, { id: ctx.p5.badgeIds.LM_SULTANAHMET }, a.token)).badge;
      assertEqual(lm.isEarned, true, 'badge(LM_SULTANAHMET).isEarned');
      assertEqual(lm.earnedAt, ctx.p5.earnedAt.LM_SULTANAHMET, 'badge detail earnedAt equals the collection');
      assertEqual(lm.condition.rule, 'LANDMARK_ZONE', 'landmark condition rule');
      assertEqual(lm.relatedPlace.id, (await placeOf(ctx, 'SULTANAHMET')).id, 'landmark badge place');
      same(lm.progress, { current: 1, target: 1 }, 'landmark badge progress');
      const city = (await gqlOk(DETAIL, { id: ctx.p5.badgeIds.CITY_ISTANBUL }, a.token)).badge;
      assertEqual(city.condition.rule, 'CITY_VISIT', 'city condition rule');
      assertEqual(city.relatedCity.code, '34', 'city badge city');
      const open = (await gqlOk(DETAIL, { id: ctx.p5.badgeIds.LM_GALATA }, a.token)).badge;
      assertEqual(open.isEarned, false, 'an unearned landmark badge');
      assertEqual(open.earnedAt, null, 'an unearned badge has no earnedAt');
      const q = ctx.p5.u.q;
      const other = (await gqlOk(DETAIL, { id: ctx.p5.badgeIds.LM_GALATA, u: q.id }, a.token)).badge;
      assertEqual(other.isEarned, true, 'A reads the Galata badge of the public user Q');
    },
  },
  {
    name: 'badges, privacy: a stranger sees the collection of the private user P as hidden, without earned data',
    async run(ctx) {
      const { a, p } = ctx.p5.u;
      const hidden = (await gqlOk(COLLECTION, { u: p.id }, a.token)).badgeCollection;
      assertEqual(hidden.isContentHidden, true, 'isContentHidden for a stranger');
      assertEqual(hidden.badges.length, 0, 'no badges for a stranger');
      assertEqual(hidden.monthlyBadges.length, 0, 'no monthly badges for a stranger');
      assertEqual(hidden.earnedCount, 3, 'earnedCount is always visible');
      const detail = (await gqlOk(
        'query($id: ID!, $u: ID) { badge(id: $id, userId: $u) { isEarned earnedAt progress { current } isContentHidden badge { code } } }',
        { id: ctx.p5.badgeIds.LM_SULTANAHMET, u: p.id }, a.token,
      )).badge;
      assertEqual(detail.isContentHidden, true, 'badge(...) of a private user is hidden');
      assertEqual(detail.isEarned, false, 'badge(...) of a private user shows nothing earned');
      assertEqual(detail.earnedAt, null, 'badge(...) of a private user has no date');
      assertEqual(detail.progress, null, 'badge(...) of a private user has no progress');
      assertEqual(detail.badge.code, 'LM_SULTANAHMET', 'the catalog data stays');
      const own = (await gqlOk(COLLECTION, { u: p.id }, p.token)).badgeCollection;
      assertEqual(own.isContentHidden, false, 'the owner is never hidden');
      same(own.badges.filter((b) => b.isEarned).map((b) => b.badge.code).sort(), [...p.journey.badges].sort(), 'P own earned badges');
      const unknown = await gql(COLLECTION, { u: randomUUID() }, a.token);
      assertEqual(unknown.code, 'NOT_FOUND', 'badgeCollection of an unknown user');
    },
  },
  {
    name: 'challenges: ACTIVE shows the progress of the journey, COMPLETED the badge challenge with its reward in the ledger',
    async run(ctx) {
      const month = await currentMonth(ctx.p5.u.a);
      for (const who of ['a', 'q', 'r']) {
        const u = ctx.p5.u[who];
        const active = await challenges(u, 'ACTIVE');
        assertEqual(active.length, TEMPLATES.length - 1, `${who}: eleven active challenges (twelve templates, one completed)`);
        const expected = u.journey.progress();
        for (const code of u.journey.completed) delete expected[code];
        assertActive(active, expected, month, `${who} ACTIVE`);
        const done = await challenges(u, 'COMPLETED');
        assertEqual(done.length, 1, `${who}: one completed challenge`);
        const c = done[0];
        assertEqual(templateOf(c.title), 'BADGE_COMPLETION', `${who}: the completed challenge`);
        assertEqual(c.status, 'COMPLETED', 'completed status');
        assertEqual(c.current, 3, 'completed progress equals the target');
        assertEqual(c.target, 3, 'completed target');
        assertEqual(c.rewardPoints, 150, 'completed reward');
        assert(c.completedAt, 'completedAt is set');
        assertEqual(c.unit, 'BADGES', 'unit of BADGES_EARNED');
        assertEqual((await challenges(u, 'PAST')).length, 0, `${who}: nothing ended before the account existed`);
        const h = await history(u);
        const rewards = h.rows.filter((r) => r.node.reason === 'CHALLENGE_COMPLETED');
        assertEqual(rewards.length, 1, `${who}: one CHALLENGE_COMPLETED ledger row`);
        assertEqual(rewards[0].node.amount, 150, 'ledger reward');
        assertEqual(rewards[0].node.challengeTitle, c.title, 'the ledger row names the challenge');
      }
      const a = ctx.p5.u.a;
      const types = await notificationTypes(a);
      same(types.notifications.edges.map((e) => e.node.type).sort(),
        ['BADGE_EARNED', 'BADGE_EARNED', 'BADGE_EARNED', 'BADGE_EARNED', 'CHALLENGE_COMPLETED'], 'A notifications of the awards');
      assertEqual(types.unreadNotificationCount, 5, 'A unread notifications');
    },
  },
  {
    name: 'leaderboard: FRIENDS gives the exact order and ranks, GLOBAL the relative order, for THIS_MONTH and ALL_TIME',
    async run(ctx) {
      const { a, q, r, p } = ctx.p5.u;
      const month = await currentMonth(a);
      for (const period of ['THIS_MONTH', 'ALL_TIME']) {
        const f = await friends(a, period);
        assertEqual(f.audience, 'FRIENDS', 'audience');
        assertEqual(f.period, period, 'period');
        assertEqual(f.month, period === 'THIS_MONTH' ? month : null, `${period} month`);
        same(f.edges.map((e) => e.node.user.id), [a.id, r.id, q.id], `${period} FRIENDS order (A 560, R 555, Q 475)`);
        same(f.edges.map((e) => e.node.rank), [1, 2, 3], `${period} FRIENDS ranks`);
        same(f.edges.map((e) => e.node.points), [560, 555, 475], `${period} FRIENDS points`);
        same(f.viewer, { isRanked: true, rank: 1, points: 560, specialBadge: null }, `${period} FRIENDS viewer`);
        assert(f.edges.every((e) => e.node.specialBadge === null), `${period}: no winner badge yet`);
        const own = await friends(q, period);
        same(own.edges.map((e) => e.node.user.id), [q.id], `${period} FRIENDS of Q (follows nobody)`);
        const g = await globalRows(a, period, [a.id, r.id, q.id, p.id]);
        const rank = (u) => g.found.get(u.id).rank;
        assert(rank(a) < rank(r) && rank(r) < rank(q), `${period} GLOBAL relative order A, R, Q`);
        assertEqual(g.found.get(a.id).points, 560, `${period} GLOBAL points of A`);
        assertEqual(g.found.get(r.id).points, 555, `${period} GLOBAL points of R`);
        assertEqual(g.found.get(q.id).points, 475, `${period} GLOBAL points of Q`);
        assertEqual(g.found.get(p.id).user.isContentHidden, true, `${period} GLOBAL: P is a row with basic identity only (BR-10.8)`);
        assertEqual(g.found.get(p.id).specialBadge, null, `${period} GLOBAL: no badge of a private user`);
        const viewer = (await board(a, 'GLOBAL', period)).viewer;
        assertEqual(viewer.isRanked, true, `${period} GLOBAL viewer isRanked`);
        assertEqual(viewer.points, 560, `${period} GLOBAL viewer points`);
        assertEqual(viewer.rank, rank(a), `${period} GLOBAL viewer rank equals the rank of the row of A`);
      }
    },
  },
  {
    name: 'statistics: userStatistics matches the journey; a stranger gets null for the private user',
    async run(ctx) {
      const { a, q, p } = ctx.p5.u;
      const month = await currentMonth(a);
      const m = a.journey.statistics();
      const s = (await gqlOk(STATS, { u: a.id }, a.token)).userStatistics;
      assertEqual(s.totalCheckIns, 3, 'totalCheckIns (the cooldown check-in counts)');
      assertEqual(s.totalCheckIns, m.totalCheckIns, 'model totalCheckIns');
      assertEqual(s.uniquePlaces, 2, 'uniquePlaces');
      assertEqual(s.citiesVisited, 1, 'citiesVisited');
      assertEqual(s.countriesVisited, 1, 'countriesVisited');
      assertEqual(s.totalPoints, 560, 'totalPoints');
      assertEqual(s.month, month, 'month');
      assertEqual(s.badgesEarned, 4, 'badgesEarned');
      assertEqual(s.challengesCompleted, 1, 'challengesCompleted');
      assertEqual(s.mostVisitedPlace.place.id, (await placeOf(ctx, 'SULTANAHMET')).id, 'mostVisitedPlace');
      assertEqual(s.mostVisitedPlace.visitCount, 2, 'mostVisitedPlace visitCount');
      same({ ...s.mostVisitedCity, key: undefined, name: undefined }, { provinceCode: '34', countryCode: 'TR', visitCount: 3 }, 'mostVisitedCity');
      assert(s.mostVisitedCity.key && s.mostVisitedCity.name, 'mostVisitedCity key and name');
      assertEqual(s.longestStreakDays, m.streak, 'longestStreakDays (check-ins of one day count once)');
      same(s.categoryDistribution.map((c) => ({ category: c.category.code, placesCount: c.placesCount })), m.categories, 'categoryDistribution');
      same(s.categoryDistribution.map((c) => `${c.category.code}:${c.placesCount}`), ['HISTORIC_SITE:1', 'PLACE_OF_WORSHIP:1'], 'categoryDistribution values (equal counts: by category code)');
      assertEqual(s.provinces.visited, 1, 'provinces visited');
      assertEqual(s.provinces.total, 81, 'provinces total');
      same(s.provinces.visitedCodes, ['34'], 'provinces include 34');
      const profile = await gqlOk('query($u: ID!) { user(id: $u) { checkInsCount uniquePlacesCount earnedBadgesCount totalPoints } }', { u: a.id }, a.token);
      same(profile.user, { checkInsCount: 3, uniquePlacesCount: 2, earnedBadgesCount: 4, totalPoints: 560 }, 'the profile agrees with the statistics (BR-21.2)');
      const seen = (await gqlOk(STATS, { u: q.id }, a.token)).userStatistics;
      assertEqual(seen.totalCheckIns, 1, 'A reads the statistics of the public user Q');
      const hidden = await gqlOk(STATS, { u: p.id }, a.token);
      assertEqual(hidden.userStatistics, null, 'a stranger gets null statistics for the private user P');
      const own = await gqlOk(STATS, { u: p.id }, p.token);
      assertEqual(own.userStatistics.totalCheckIns, 1, 'P reads own statistics');
    },
  },
  {
    name: 'deleteCheckIn, non-scoring: removing the cooldown check-in changes no points, badge or challenge',
    async run(ctx) {
      const a = ctx.p5.u.a;
      const entry = a.ins[2];
      assertEqual(entry.landmark, 'SULTANAHMET', 'the cooldown check-in');
      a.journey.remove(entry.index);
      const user = await deleteCheckIn(a, entry);
      assertEqual(user.totalPoints, 560, 'total points after deleting a non-scoring check-in');
      assertEqual(user.checkInsCount, 2, 'check-in count');
      const h = await history(a);
      assertHistoryGroups(h, a.journey, 'ledger after the non-scoring deletion');
      await assertPointsAgree(ctx, 'a', 'after the non-scoring deletion');
    },
  },
  {
    name: 'deletion reversal: REVERSAL lines, lower points, a new leaderboard order, badges stay, active challenges recounted',
    async run(ctx) {
      const { a, q, r } = ctx.p5.u;
      const entry = a.ins[1];
      assertEqual(entry.landmark, 'AYASOFYA', 'the check-in to delete');
      const reversal = a.journey.remove(entry.index);
      same([...reversal].sort(), ['REVERSAL:-10:CHECKIN_BASE', 'REVERSAL:-15:FIRST_VISIT_PLACE', 'REVERSAL:-5:CHECKIN_WITH_PHOTO'], 'model reversal rows');
      const user = await deleteCheckIn(a, entry);
      assertEqual(user.totalPoints, 530, 'total points after the deletion (560 - 30, the badge points stay)');
      assertEqual(user.earnedBadgesCount, 4, 'earned badges stay (BR-6.5)');
      const h = await history(a);
      assertHistoryGroups(h, a.journey, 'ledger after the deletion');
      assert(h.rows.slice(0, 3).every((r) => r.node.reason === 'REVERSAL' && r.node.amount < 0), 'the three newest ledger rows are REVERSAL lines');
      assert(h.rows.slice(0, 3).some((r) => r.node.reversedReason === 'FIRST_VISIT_PLACE' && r.node.placeName), 'the place reversal names the place');
      const pts = await assertPointsAgree(ctx, 'a', 'after the deletion');
      assertEqual(pts.total, 530, 'total');
      assertEqual(pts.monthly, 530, 'monthly points drop with the reversal (the month is open, BR-6.4)');

      for (const period of ['THIS_MONTH', 'ALL_TIME']) {
        const f = await friends(a, period);
        same(f.edges.map((e) => e.node.user.id), [r.id, a.id, q.id], `${period} FRIENDS order after the deletion (R 555, A 530, Q 475)`);
        same(f.edges.map((e) => e.node.points), [555, 530, 475], `${period} FRIENDS points after the deletion`);
        same(f.viewer, { isRanked: true, rank: 2, points: 530, specialBadge: null }, `${period} FRIENDS viewer after the deletion`);
        const g = await globalRows(a, period, [a.id, r.id, q.id]);
        assert(g.found.get(r.id).rank < g.found.get(a.id).rank && g.found.get(a.id).rank < g.found.get(q.id).rank,
          `${period} GLOBAL relative order R, A, Q after the deletion`);
        assertEqual(g.viewer.rank, g.found.get(a.id).rank, `${period} GLOBAL viewer rank after the deletion`);
      }

      const s = (await gqlOk(STATS, { u: a.id }, a.token)).userStatistics;
      const m = a.journey.statistics();
      assertEqual(s.totalCheckIns, 1, 'statistics totalCheckIns after both deletions');
      assertEqual(s.uniquePlaces, 1, 'statistics uniquePlaces');
      assertEqual(s.totalPoints, 530, 'statistics totalPoints');
      assertEqual(s.badgesEarned, 4, 'statistics badgesEarned stays');
      assertEqual(s.challengesCompleted, 1, 'statistics challengesCompleted stays');
      assertEqual(s.mostVisitedPlace.place.id, (await placeOf(ctx, m.mostVisited.landmark)).id, 'statistics mostVisitedPlace');
      assertEqual(s.mostVisitedPlace.visitCount, 1, 'statistics mostVisitedPlace visitCount');
      same(s.categoryDistribution.map((c) => ({ category: c.category.code, placesCount: c.placesCount })), m.categories, 'statistics categoryDistribution');

      const collection = (await gqlOk(COLLECTION, { u: a.id }, a.token)).badgeCollection;
      same(collection.badges.filter((b) => b.isEarned).map((b) => b.badge.code).sort(), [...a.journey.badges].sort(), 'earned badges after the deletion');
      assertEqual(collection.earnedCount, 4, 'earnedCount after the deletion');
      assert(collection.badges.find((b) => b.badge.code === 'LM_AYASOFYA').isEarned, 'the badge of the deleted check-in stays (BR-6.5)');

      const month = await currentMonth(a);
      assertActive(await challenges(a, 'ACTIVE'), a.journey.activeProgress(), month, 'A ACTIVE after the deletion (recounted, BR-6.6)');
      const done = await challenges(a, 'COMPLETED');
      same(done.map((c) => templateOf(c.title)), ['BADGE_COMPLETION'], 'COMPLETED stays after the deletion (BR-6.6)');
      assert((await history(a)).rows.some((x) => x.text === 'CHALLENGE_COMPLETED:150:BADGE_COMPLETION'), 'the challenge reward stays in the ledger');
    },
  },
  {
    name: 'phase 5 cleanup: every check-in of A, Q, R and P is deleted; only badge and challenge rewards remain',
    async run(ctx) {
      for (const who of ['a', 'q', 'r', 'p']) {
        const u = ctx.p5.u[who];
        for (const entry of u.ins) {
          if (u.journey.checkIns[entry.index].deleted) continue;
          u.journey.remove(entry.index);
          await deleteCheckIn(u, entry);
        }
        const h = await history(u);
        assertHistoryGroups(h, u.journey, `${who} ledger after cleanup`);
        const badgePoints = 50 * u.journey.badges.length + 150;
        assertEqual(h.totalPoints, badgePoints, `${who}: only the badge and challenge rewards remain (BR-6.5, BR-6.6)`);
        assertEqual(u.journey.total(), badgePoints, `${who}: model total after cleanup`);
        const s = (await gqlOk(STATS, { u: u.id }, u.token)).userStatistics;
        assertEqual(s.totalCheckIns, 0, `${who}: no check-ins left`);
        assertEqual(s.mostVisitedPlace, null, `${who}: no most visited place`);
        assertEqual(s.longestStreakDays, 0, `${who}: no streak`);
      }
    },
  },
];
