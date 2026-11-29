// Phase 8 journey: the admin API as the development administrator (docs/ops/ADMIN_API.md, API_CONTRACT section 10 "Admin").
// Users and suspension (invisibility checked through user reads), configuration and point rule edits, a place edit and a category
// edit, badge and template edits, reports and content removal, flagged check-ins, feedback, usage statistics and the audit log.
// Everything that is changed is restored in the same step, and the audit log is compared with the list of the writes at the end.
// The creation of a badge and of a challenge through the API (ADM-9) and the monthly archive run on the throwaway backend (Phase 10),
// because a new active challenge would show up in the ACTIVE list of every later user of the main database.
import { randomUUID } from 'node:crypto';
import {
  assert, assertEqual, gql, gqlOk, signUp, signIn, adminSession, tinyPng, uploadMedia,
} from './lib.mjs';

const KIZ_KULESI = { latitude: 41.0211, longitude: 29.0041, accuracyMeters: 10 };
const GALATA = { latitude: 41.0256, longitude: 28.9741, accuracyMeters: 10 };
const CREATE = 'mutation($i: CreateCheckInInput!) { createCheckIn(input: $i) { scoringEligible nonScoringReason points { total lines { reason amount } } checkIn { id photos { id } } } }';
const USER_FIELDS = 'id username email firstName lastName role verified suspended suspendedAt createdAt checkInsCount followersCount followingCount badgesCount totalPoints';

export const steps = [
  {
    name: 'phase 8: the admin API refuses anonymous and ordinary callers; the administrator signs in; leftovers of an aborted run are cleared',
    async run(ctx) {
      const p = (ctx.p8 = { wrote: [] });
      const clock = (await gqlOk('{ appInfo { serverTime } }')).appInfo.serverTime;
      p.windowFrom = clock;
      p.o = await signUp('Olcay', 'Owner', { label: 'api-smoke p8 o' });
      p.r = await signUp('Rana', 'Reporter', { label: 'api-smoke p8 r' });
      p.s = await signUp('Selim', 'Suspect', { label: 'api-smoke p8 s' });
      p.users = [p.o, p.r, p.s];
      assertEqual((await gql('{ adminUsers { edges { node { id } } } }')).code, 'UNAUTHENTICATED', 'adminUsers without a token');
      assertEqual((await gql('{ adminUsers { edges { node { id } } } }', {}, p.r.token)).code, 'FORBIDDEN', 'adminUsers as an ordinary user');
      assertEqual((await gql('{ adminPointRules { code } }', {}, p.r.token)).code, 'FORBIDDEN', 'adminPointRules as an ordinary user');
      p.admin = await adminSession();
      assertEqual(p.admin.role, 'ADMIN', 'the development administrator has the role ADMIN');
      p.a = (query, variables = {}) => gqlOk(query, variables, p.admin.token);
      p.awrite = async (action, query, variables = {}) => {
        const d = await p.a(query, variables);
        p.wrote.push(action);
        return d;
      };
      // A run that stopped half way may have left an override: put the settings this module changes back to their defaults first.
      const config = (await p.a('{ adminConfig { key overridden value defaultValue } }')).adminConfig;
      for (const key of ['explore.previewSize', 'auth.codeResendCooldownSeconds']) {
        const entry = config.find((c) => c.key === key);
        assert(entry, `adminConfig lists ${key}`);
        if (entry.overridden) await p.a('mutation($k: String!) { adminUpdateConfig(input: { key: $k, value: null }) { key } }', { k: key });
      }
      const rules = (await p.a('{ adminPointRules { code amount } }')).adminPointRules;
      const base = rules.find((r) => r.code === 'CHECKIN_BASE');
      if (base.amount !== 10) await p.a('mutation { adminUpdatePointRule(input: { code: CHECKIN_BASE, amount: 10 }) { code } }');
      p.rules = (await p.a('{ adminPointRules { code amount } }')).adminPointRules;
      const newest = (await p.a('{ adminAuditLog(first: 1) { edges { node { id } } } }')).adminAuditLog.edges[0];
      p.auditBaseline = newest ? newest.node.id : null;
    },
  },
  {
    name: 'phase 8: adminUsers (search, filters, paging, bounds) shows the users of this run with exact counters',
    async run(ctx) {
      const { a, o, r, s } = ctx.p8;
      const find = async (user) => (await a(
        `query($t: String) { adminUsers(search: $t, first: 5) { edges { cursor node { ${USER_FIELDS} } } pageInfo { hasNextPage } } }`, { t: user.username },
      )).adminUsers.edges.map((e) => e.node);
      const [found] = await find(o);
      assertEqual(found.id, o.id, 'adminUsers finds O by username');
      assertEqual(found.email, o.email, 'email');
      assertEqual(found.role, 'USER', 'role');
      assertEqual(found.verified, true, 'verified');
      assertEqual(found.suspended, false, 'suspended');
      assertEqual(found.suspendedAt, null, 'suspendedAt');
      for (const k of ['checkInsCount', 'followersCount', 'followingCount', 'badgesCount', 'totalPoints']) assertEqual(found[k], 0, `fresh ${k}`);
      assertEqual((await find({ username: o.email.toUpperCase() })).length, 1, 'the search matches the email, case-insensitively');
      assertEqual((await find({ username: 'Çelik-nobody-xyz' })).length, 0, 'no match');
      const newestFirst = (await a(`{ adminUsers(first: 3) { edges { node { id createdAt } } pageInfo { hasNextPage endCursor } } }`)).adminUsers;
      const times = newestFirst.edges.map((e) => e.node.createdAt);
      assertEqual(JSON.stringify(times), JSON.stringify([...times].sort().reverse()), 'newest account first');
      assertEqual(newestFirst.edges[0].node.id, s.id, 'the newest account is the last one registered');
      assertEqual(newestFirst.pageInfo.hasNextPage, true, 'more accounts exist');
      const next = (await a('query($c: String) { adminUsers(first: 2, after: $c) { edges { node { id } } } }', { c: newestFirst.pageInfo.endCursor })).adminUsers.edges;
      assert(next.every((e) => !newestFirst.edges.some((x) => x.node.id === e.node.id)), 'the next page repeats nothing');
      const unverified = (await a('{ adminUsers(unverified: true, first: 50) { edges { node { verified } } } }')).adminUsers.edges;
      assert(unverified.every((e) => e.node.verified === false), 'the unverified filter returns only unverified accounts');
      assertEqual((await gql('{ adminUsers(first: 0) { edges { node { id } } } }', {}, ctx.p8.admin.token)).code, 'VALIDATION_FAILED', 'first 0');
      assertEqual((await gql('{ adminUsers(first: 51) { edges { node { id } } } }', {}, ctx.p8.admin.token)).code, 'VALIDATION_FAILED', 'first 51');
      assertEqual((await gql('{ adminUsers(after: "zzz") { edges { node { id } } } }', {}, ctx.p8.admin.token)).code, 'VALIDATION_FAILED', 'a bad cursor');
      assert(r.id && s.id, 'users exist');
    },
  },
  {
    name: 'phase 8: check-ins of O (photo, scoring) and S (public), a comment, a follow, a mocked-location check-in that gets flagged',
    async run(ctx) {
      const p = ctx.p8;
      const { o, r, s } = p;
      const up = await uploadMedia(tinyPng(), o.token);
      assertEqual(up.status, 201, 'photo upload');
      const first = await gqlOk(CREATE, {
        i: { clientRequestId: randomUUID(), placeId: await placeId(o.token, 'Kız Kulesi'), position: KIZ_KULESI, caption: 'Kiz Kulesi by O', mediaIds: [up.body.id] },
      }, o.token);
      assertEqual(first.createCheckIn.scoringEligible, true, 'the first check-in of O scores');
      p.o1 = { id: first.createCheckIn.checkIn.id, photoId: first.createCheckIn.checkIn.photos[0].id, total: first.createCheckIn.points.total };
      assertEqual(first.createCheckIn.points.lines.find((l) => l.reason === 'CHECKIN_BASE').amount, 10, 'CHECKIN_BASE is 10 before the edit');
      // A check-in that reports a mocked position is saved and flagged, never scored (BR-3.10).
      const mocked = await gqlOk(CREATE, {
        i: { clientRequestId: randomUUID(), placeId: await placeId(o.token, 'Galata Kulesi'), position: { ...GALATA, isMocked: true }, caption: 'mocked by O' },
      }, o.token);
      assertEqual(mocked.createCheckIn.scoringEligible, false, 'a mocked check-in does not score');
      assertEqual(mocked.createCheckIn.nonScoringReason, 'MOCKED_LOCATION', 'MOCKED_LOCATION');
      p.o2 = { id: mocked.createCheckIn.checkIn.id };
      const sc = await gqlOk(CREATE, {
        i: { clientRequestId: randomUUID(), placeId: await placeId(s.token, 'Galata Kulesi'), position: GALATA, caption: 'Galata by S' },
      }, s.token);
      p.s1 = { id: sc.createCheckIn.checkIn.id };
      await gqlOk('mutation($u: ID!) { follow(input: { userId: $u }) { user { viewerRelationship } } }', { u: s.id }, r.token);
      const comment = await gqlOk(
        'mutation($i: AddCommentInput!) { addComment(input: $i) { comment { id } checkIn { commentCount } } }', { i: { checkInId: p.o1.id, body: 'Spam comment of O' } }, o.token,
      );
      p.comment = comment.addComment.comment.id;
      assertEqual(comment.addComment.checkIn.commentCount, 1, 'commentCount');
    },
  },
  {
    name: 'phase 8: suspension (BR-12.10): the user disappears from reads, feeds, search and sign-in; unsuspension restores everything',
    async run(ctx) {
      const p = ctx.p8;
      const { a, awrite, r, s, o } = p;
      const feedHas = async () => (await gqlOk('{ homeFeed(first: 50) { edges { node { id } } } }', {}, r.token)).homeFeed.edges.some((e) => e.node.id === p.s1.id);
      const visible = async () => (await gql('query($u: ID!) { user(id: $u) { id username } }', { u: s.id }, r.token)).data?.user?.id === s.id;
      const searchable = async () => (await gqlOk('query($t: String!) { searchUsers(text: $t) { edges { node { id } } } }', { t: s.username }, r.token)).searchUsers.edges.length === 1;
      assert((await feedHas()) && (await visible()) && (await searchable()), 'S is visible to R before the suspension');
      const stats = async () => (await a('{ adminUsageStats { users { suspended } } }')).adminUsageStats.users.suspended;
      const before = await stats();
      const d = await awrite('USER_SUSPEND', `mutation($u: ID!) { adminSuspendUser(input: { userId: $u }) { ${USER_FIELDS} } }`, { u: s.id });
      assertEqual(d.adminSuspendUser.suspended, true, 'suspended');
      assert(d.adminSuspendUser.suspendedAt, 'suspendedAt is set');
      assertEqual(await stats(), before + 1, 'usage statistics count the suspended account');
      assertEqual((await gql('query($u: ID!) { user(id: $u) { id } }', { u: s.id }, r.token)).code, 'NOT_FOUND', 'user(S) as R');
      assertEqual(await searchable(), false, 'S is not searchable');
      assertEqual(await feedHas(), false, 'the check-in of S leaves the feed');
      assertEqual((await gql('query($u: ID!) { checkIn(id: $u) { id } }', { u: p.s1.id }, r.token)).code, 'NOT_FOUND', 'checkIn of S');
      assertEqual((await gql('query($u: ID!) { userCheckIns(userId: $u) { edges { node { id } } } }', { u: s.id }, r.token)).code, 'NOT_FOUND', 'userCheckIns of S');
      assertEqual((await gql('{ me { id } }', {}, s.token)).code, 'UNAUTHENTICATED', 'the access token of S stops working at once (D-047)');
      assertEqual((await gql('mutation($i: LoginInput!) { login(input: $i) { accessToken } }', { i: { login: s.username, password: s.password } })).code, 'ACCOUNT_SUSPENDED', 'login of S');
      const listed = (await a('{ adminUsers(suspended: true, first: 50) { edges { node { id suspended } } } }')).adminUsers.edges;
      assert(listed.some((e) => e.node.id === s.id), 'adminUsers(suspended: true) lists S');
      const self = await gql(`mutation($u: ID!) { adminSuspendUser(input: { userId: $u }) { id } }`, { u: p.admin.id }, p.admin.token);
      assertEqual(self.code, 'VALIDATION_FAILED', 'an administrator cannot be suspended');
      assertEqual(self.errors[0].extensions.fields[0].rule, 'AdminAccount', 'the rule AdminAccount');
      assertEqual((await gql(`mutation { adminSuspendUser(input: { userId: "${randomUUID()}" }) { id } }`, {}, p.admin.token)).code, 'NOT_FOUND', 'an unknown user');

      const back = await awrite('USER_UNSUSPEND', `mutation($u: ID!) { adminUnsuspendUser(input: { userId: $u }) { id suspended suspendedAt } }`, { u: s.id });
      assertEqual(back.adminUnsuspendUser.suspended, false, 'unsuspended');
      assertEqual(back.adminUnsuspendUser.suspendedAt, null, 'suspendedAt cleared');
      assertEqual(await stats(), before, 'the suspended count is back');
      assert((await feedHas()) && (await visible()) && (await searchable()), 'S is visible again, with follows and content kept');
      p.s = { ...s, ...(await signIn(s.username, s.password, 'api-smoke p8 s again')) };
      assert(o.id, 'owner exists');
    },
  },
  {
    name: 'phase 8: configuration (bounds, effective at once, restored) and point rules (never retroactive, restored)',
    async run(ctx) {
      const p = ctx.p8;
      const { a, awrite, o, r } = p;
      const entry = (list, key) => list.find((c) => c.key === key);
      const cfg = (await a('{ adminConfig { key type defaultValue value overridden minimum maximum } }')).adminConfig;
      assert(cfg.length >= 20, 'adminConfig lists the BR-2 settings');
      const preview = entry(cfg, 'explore.previewSize');
      assertEqual(preview.defaultValue, '10', 'explore.previewSize default');
      assertEqual(preview.overridden, false, 'no override at the start');
      assertEqual(`${preview.minimum}..${preview.maximum}`, '1..10', 'explore.previewSize bounds');
      const set = (key, value) => gql('mutation($k: String!, $v: String) { adminUpdateConfig(input: { key: $k, value: $v }) { key value overridden } }', { k: key, v: value }, p.admin.token);
      const rule = async (r1) => (await set('explore.previewSize', r1)).errors[0].extensions.fields[0].rule;
      assertEqual(await rule('abc'), 'Format', 'a value that is not a number');
      assertEqual(await rule('99'), 'Range', 'a value over the bound');
      assertEqual((await set('no.such.key', '1')).errors[0].extensions.fields[0].rule, 'Unknown', 'an unknown key');
      const sectionSize = async () => (await gqlOk('{ exploreSections { kind places { place { id } } } }', {}, r.token)).exploreSections.find((s) => s.kind === 'BADGE_PLACES').places.length;
      assertEqual(await sectionSize(), 10, 'preview size before the edit');
      const changed = await awrite('CONFIG_UPDATE', 'mutation { adminUpdateConfig(input: { key: "explore.previewSize", value: "3" }) { key value overridden } }');
      assertEqual(changed.adminUpdateConfig.value, '3', 'the new value');
      assertEqual(changed.adminUpdateConfig.overridden, true, 'overridden');
      assertEqual(await sectionSize(), 3, 'effective on the next request, with no restart (ADM-9)');
      const restored = await awrite('CONFIG_UPDATE', 'mutation { adminUpdateConfig(input: { key: "explore.previewSize", value: null }) { key value overridden } }');
      assertEqual(restored.adminUpdateConfig.value, '10', 'the default is back');
      assertEqual(restored.adminUpdateConfig.overridden, false, 'no override');
      assertEqual(await sectionSize(), 10, 'preview size after the restore');

      const rules = (await a('{ adminPointRules { code amount } }')).adminPointRules;
      assertEqual(rules.length, 7, 'seven point rules with a fixed amount');
      assertEqual(rules.find((x) => x.code === 'CHECKIN_BASE').amount, 10, 'CHECKIN_BASE (SEED_CATALOG section 2)');
      const rulePayload = (code, amount) => gql('mutation($c: PointReason!, $a: Int!) { adminUpdatePointRule(input: { code: $c, amount: $a }) { code amount } }', { c: code, a: amount }, p.admin.token);
      assertEqual((await rulePayload('CHALLENGE_COMPLETED', 5)).errors[0].extensions.fields[0].rule, 'NotAllowed', 'a reason without a fixed amount');
      assertEqual((await rulePayload('CHECKIN_BASE', -1)).code, 'VALIDATION_FAILED', 'a negative amount');
      assertEqual((await rulePayload('CHECKIN_BASE', 100001)).code, 'VALIDATION_FAILED', 'an amount over the bound');
      const ledgerBefore = await gqlOk('{ pointHistory(first: 5) { totalPoints } }', {}, o.token);
      await awrite('POINT_RULE_UPDATE', 'mutation { adminUpdatePointRule(input: { code: CHECKIN_BASE, amount: 12 }) { code amount } }');
      const second = await gqlOk(CREATE, {
        i: { clientRequestId: randomUUID(), placeId: await placeId(r.token, 'Kız Kulesi'), position: KIZ_KULESI, caption: 'R after the edit' },
      }, r.token);
      assertEqual(second.createCheckIn.points.lines.find((l) => l.reason === 'CHECKIN_BASE').amount, 12, 'the next award uses the new amount (ADM-9)');
      p.r1 = { id: second.createCheckIn.checkIn.id };
      assertEqual((await gqlOk('{ pointHistory(first: 5) { totalPoints } }', {}, o.token)).pointHistory.totalPoints, ledgerBefore.pointHistory.totalPoints, 'the edit is never retroactive');
      await awrite('POINT_RULE_UPDATE', 'mutation { adminUpdatePointRule(input: { code: CHECKIN_BASE, amount: 10 }) { code amount } }');
      assertEqual(JSON.stringify((await a('{ adminPointRules { code amount } }')).adminPointRules), JSON.stringify(p.rules), 'the point rules are restored');
    },
  },
  {
    name: 'phase 8: places and categories (rename and restore, hide and show, category names) and the badge and challenge lists',
    async run(ctx) {
      const p = ctx.p8;
      const { a, awrite, r } = p;
      const place = (await a('query($t: String) { adminPlaces(search: $t, first: 5) { edges { node { id name category provider adminEdited active latitude longitude countryCode provinceCode } } } }', { t: 'Galata' }))
        .adminPlaces.edges.map((e) => e.node).find((n) => n.name === 'Galata Kulesi');
      assert(place, 'adminPlaces finds Galata Kulesi');
      assertEqual(place.active, true, 'active');
      const upd = (input) => awrite('PLACE_UPDATE', 'mutation($i: AdminUpdatePlaceInput!) { adminUpdatePlace(input: $i) { id name active adminEdited latitude longitude } }', { i: { id: place.id, ...input } });
      const renamed = await upd({ name: 'Galata Kulesi (smoke)' });
      assertEqual(renamed.adminUpdatePlace.name, 'Galata Kulesi (smoke)', 'renamed');
      assertEqual(renamed.adminUpdatePlace.adminEdited, true, 'adminEdited');
      const hit = (await gqlOk('query($t: String!) { searchPlaces(text: $t) { place { id name } } }', { t: 'Galata Kulesi (smoke)' }, r.token)).searchPlaces;
      assert(hit.some((x) => x.place.id === place.id), 'users find the place under the new name at once');
      assertEqual((await gql(`mutation { adminUpdatePlace(input: { id: "${place.id}", latitude: 123 }) { id } }`, {}, p.admin.token)).code, 'VALIDATION_FAILED', 'a latitude out of range');
      const back = await upd({ name: place.name });
      assertEqual(back.adminUpdatePlace.name, place.name, 'the name is restored');
      await upd({ active: false });
      const hidden = await gqlOk('query($t: String!) { searchPlaces(text: $t) { place { id } } }', { t: 'Galata Kulesi' }, r.token);
      assertEqual(hidden.searchPlaces.some((x) => x.place.id === place.id), false, 'an inactive place is left out of search');
      const refused = await gql(CREATE, { i: { clientRequestId: randomUUID(), placeId: place.id, position: GALATA } }, r.token);
      assertEqual(refused.code, 'PLACE_NOT_FOUND', 'no check-in at an inactive place');
      await upd({ active: true });
      assertEqual((await a('{ adminPlaces(first: 1, search: "Galata Kulesi") { edges { node { id active name } } } }')).adminPlaces.edges[0].node.active, true, 'active again');

      const cats = (await a('{ adminPlaceCategories { code nameTr nameEn iconKey active checkInRadiusMeters sortOrder placeCount } }')).adminPlaceCategories;
      assertEqual(cats.length, 16, 'sixteen categories');
      const cafe = cats.find((c) => c.code === 'CAFE');
      const catUpd = (input) => awrite('CATEGORY_UPDATE', 'mutation($i: AdminUpdatePlaceCategoryInput!) { adminUpdatePlaceCategory(input: $i) { code nameEn iconKey active } }', { i: { code: 'CAFE', ...input } });
      await catUpd({ nameEn: 'Coffee House (smoke)' });
      const en = await gqlOk('{ placeCategories { code name } }', {}, r.token, { 'Accept-Language': 'en' });
      assertEqual(en.placeCategories.find((c) => c.code === 'CAFE').name, 'Coffee House (smoke)', 'the new category name is served at once');
      await catUpd({ nameEn: cafe.nameEn });
      assertEqual((await a('{ adminPlaceCategories { code nameEn } }')).adminPlaceCategories.find((c) => c.code === 'CAFE').nameEn, cafe.nameEn, 'the category name is restored');

      // Badges and challenge templates: lists, a texts edit with a restore, and an edit that must not touch the running instance.
      const badges = (await a('{ adminBadges { id code group tier ruleType rewardPoints effectiveRewardPoints inCollection active sortOrder nameEn earnedCount } }')).adminBadges;
      assert(badges.length >= 50, 'adminBadges lists every badge');
      const sul = badges.find((b) => b.code === 'LM_SULTANAHMET');
      assertEqual(sul.active, true, 'the landmark badge is active');
      assertEqual(sul.effectiveRewardPoints, 50, 'BADGE_STANDARD default');
      const badgeUpd = (input) => awrite('BADGE_UPDATE', 'mutation($i: AdminUpdateBadgeInput!) { adminUpdateBadge(input: $i) { id nameEn } }', { i: { id: sul.id, ...input } });
      assertEqual((await badgeUpd({ nameEn: 'Sultanahmet Mosque (smoke)' })).adminUpdateBadge.nameEn, 'Sultanahmet Mosque (smoke)', 'badge renamed');
      assertEqual((await badgeUpd({ nameEn: sul.nameEn })).adminUpdateBadge.nameEn, sul.nameEn, 'badge name restored');
      const templates = (await a('{ adminChallengeTemplates { id code ruleType target rewardPoints rewardBadgeId recurrence active nameEn } }')).adminChallengeTemplates;
      assertEqual(templates.length >= 12, true, 'twelve seeded templates');
      const tpl = templates.find((t) => t.code === 'PHOTO_CHECKIN');
      const inst = async () => (await a('query($t: ID) { adminChallenges(templateId: $t, first: 1) { edges { node { id periodKey rewardPoints target participants completions } } } }', { t: tpl.id })).adminChallenges.edges[0].node;
      const instance = await inst();
      assert(/^\d{4}-\d{2}$/.test(instance.periodKey), 'the instance of the month has a period key');
      assertEqual(instance.rewardPoints, tpl.rewardPoints, 'the instance carries the reward of the template');
      const tplUpd = (input) => awrite('CHALLENGE_TEMPLATE_UPDATE', 'mutation($i: AdminUpdateChallengeTemplateInput!) { adminUpdateChallengeTemplate(input: $i) { id rewardPoints } }', { i: { id: tpl.id, ...input } });
      assertEqual((await tplUpd({ rewardPoints: tpl.rewardPoints + 1 })).adminUpdateChallengeTemplate.rewardPoints, tpl.rewardPoints + 1, 'template reward edited');
      assertEqual((await inst()).rewardPoints, tpl.rewardPoints, 'a running instance keeps its snapshot (BR-9.1)');
      await tplUpd({ rewardPoints: tpl.rewardPoints });
      const after = (await a('{ adminChallengeTemplates { code rewardPoints } }')).adminChallengeTemplates.find((t) => t.code === 'PHOTO_CHECKIN');
      assertEqual(after.rewardPoints, tpl.rewardPoints, 'the template is restored');
    },
  },
  {
    name: 'phase 8: reports, resolution, content removal (comment, photo, check-in with reversal) and the flagged check-in list',
    async run(ctx) {
      const p = ctx.p8;
      const { a, awrite, o, r, s } = p;
      const report = (type, id, reason = 'SPAM', note) => gqlOk(
        'mutation($i: ReportContentInput!) { reportContent(input: $i) { reportId status alreadyReported } }', { i: { targetType: type, targetId: id, reason, note } }, r.token,
      ).then((d) => d.reportContent);
      const rCheckIn = await report('CHECKIN', p.o1.id, 'SPAM', 'a note');
      const rComment = await report('COMMENT', p.comment, 'HARASSMENT');
      const rUser = await report('USER', s.id, 'FAKE');
      const rPhoto = await report('PHOTO', p.o1.photoId, 'INAPPROPRIATE');
      for (const x of [rCheckIn, rComment, rUser, rPhoto]) assertEqual(x.status, 'OPEN', 'a new report is OPEN');
      assertEqual((await report('CHECKIN', p.o1.id)).alreadyReported, true, 'the repeat of the same reporter');
      const open = (await a(`{ adminReports(status: OPEN, first: 50) { edges { node { id reporterUsername subjectUsername targetType targetId reason note status createdAt
        target { exists deleted description } } } } }`)).adminReports.edges.map((e) => e.node);
      const mine = (id) => open.find((x) => x.id === id);
      for (const [x, type, target] of [[rCheckIn, 'CHECKIN', p.o1.id], [rComment, 'COMMENT', p.comment], [rUser, 'USER', s.id], [rPhoto, 'PHOTO', p.o1.photoId]]) {
        const row = mine(x.reportId);
        assert(row, `adminReports lists the ${type} report`);
        assertEqual(row.targetType, type, 'targetType');
        assertEqual(row.targetId, target, 'targetId');
        assertEqual(row.reporterUsername, r.username, 'reporter');
        assertEqual(row.target.exists, true, 'the target exists');
        assertEqual(row.target.deleted, false, 'the target is not deleted');
      }
      assertEqual(mine(rCheckIn.reportId).note, 'a note', 'the reporter note');
      assertEqual(mine(rCheckIn.reportId).subjectUsername, o.username, 'the owner of the reported check-in');
      assertEqual(mine(rUser.reportId).target.description, s.username, 'a user target is described by the username');
      const onlyUsers = (await a('{ adminReports(status: OPEN, targetType: USER, first: 50) { edges { node { targetType } } } }')).adminReports.edges;
      assert(onlyUsers.length >= 1 && onlyUsers.every((e) => e.node.targetType === 'USER'), 'the target type filter');

      const resolve = (id, status, note, same = false) => gql(
        'mutation($i: AdminResolveReportInput!) { adminResolveReport(input: $i) { id status resolvedBy resolvedAt resolutionNote } }',
        { i: { reportId: id, status, note, resolveSameTarget: same } }, p.admin.token,
      );
      const dismissed = await resolve(rUser.reportId, 'DISMISSED', 'Not fake.');
      assertEqual(dismissed.errors.length, 0, 'adminResolveReport');
      p.wrote.push('REPORT_RESOLVE');
      assertEqual(dismissed.data.adminResolveReport.status, 'DISMISSED', 'DISMISSED');
      assertEqual(dismissed.data.adminResolveReport.resolvedBy, p.admin.id, 'resolvedBy');
      assertEqual(dismissed.data.adminResolveReport.resolutionNote, 'Not fake.', 'the resolution note');
      assertEqual((await resolve(rUser.reportId, 'ACTIONED')).errors[0].extensions.fields[0].rule, 'AlreadyResolved', 'a report is resolved once');
      assertEqual((await resolve(rUser.reportId, 'OPEN')).code, 'VALIDATION_FAILED', 'OPEN is not a resolution');
      const dismissedList = (await a('{ adminReports(status: DISMISSED, first: 50) { edges { node { id } } } }')).adminReports.edges;
      assert(dismissedList.some((e) => e.node.id === rUser.reportId), 'the DISMISSED list has it');

      const remove = async (type, id, resolveOpen = false) => {
        const d = await a('mutation($i: AdminRemoveContentInput!) { adminRemoveContent(input: $i) { removed resolvedReports } }',
          { i: { targetType: type, targetId: id, reason: 'SPAM', resolveOpenReports: resolveOpen } });
        p.wrote.push('CONTENT_REMOVE'); // a repeat is audited too, with removed false
        return d.adminRemoveContent;
      };
      assertEqual(JSON.stringify(await remove('COMMENT', p.comment, true)), JSON.stringify({ removed: true, resolvedReports: 1 }), 'the comment is removed, its report resolved');
      assertEqual((await gqlOk('query($c: ID!) { comments(checkInId: $c) { edges { node { id } } } checkIn(id: $c) { commentCount } }', { c: p.o1.id }, r.token)).checkIn.commentCount, 0, 'comment_count is corrected (BR-14.5)');
      assertEqual((await remove('COMMENT', p.comment)).removed, false, 'removing it again is a no-op');
      assertEqual((await gql(`mutation { adminRemoveContent(input: { targetType: USER, targetId: "${s.id}", reason: SPAM }) { removed } }`, {}, p.admin.token)).errors[0].extensions.fields[0].rule, 'NotAllowed', 'a user is suspended, not removed');
      assertEqual((await gql(`mutation { adminRemoveContent(input: { targetType: CHECKIN, targetId: "${randomUUID()}", reason: SPAM }) { removed } }`, {}, p.admin.token)).code, 'NOT_FOUND', 'unknown content');
      assertEqual(JSON.stringify(await remove('PHOTO', p.o1.photoId, true)), JSON.stringify({ removed: true, resolvedReports: 1 }), 'the photo is removed, its report resolved');
      assertEqual((await gqlOk('query($c: ID!) { checkIn(id: $c) { photos { id } } }', { c: p.o1.id }, r.token)).checkIn.photos.length, 0, 'the check-in keeps no photo');

      // The flagged check-in (mocked location) is listed, then removed.
      const flagged = (await a('{ adminFlaggedCheckIns(first: 50) { edges { node { id userId username placeName caption flag scoringEligible createdAt } } } }')).adminFlaggedCheckIns.edges.map((e) => e.node);
      const row = flagged.find((x) => x.id === p.o2.id);
      assert(row, 'adminFlaggedCheckIns lists the mocked check-in');
      assertEqual(row.flag, 'MOCKED_LOCATION', 'the flag');
      assertEqual(row.scoringEligible, false, 'not scoring');
      assertEqual(row.username, o.username, 'the owner');
      assertEqual(row.placeName, 'Galata Kulesi', 'the place');
      assertEqual((await remove('CHECKIN', p.o2.id)).removed, true, 'the flagged check-in is removed');
      assertEqual((await a('{ adminFlaggedCheckIns(first: 50) { edges { node { id } } } }')).adminFlaggedCheckIns.edges.some((e) => e.node.id === p.o2.id), false, 'it leaves the flagged list');

      // The scoring check-in of O: removing it reverses its points (BR-6) and resolves its open report.
      const totalBefore = (await gqlOk('{ pointHistory(first: 50) { totalPoints } }', {}, o.token)).pointHistory.totalPoints;
      assertEqual(JSON.stringify(await remove('CHECKIN', p.o1.id, true)), JSON.stringify({ removed: true, resolvedReports: 1 }), 'the check-in is removed, its report resolved');
      const history = (await gqlOk('{ pointHistory(first: 50) { totalPoints edges { node { amount reason reversedReason } } } }', {}, o.token)).pointHistory;
      assert(history.edges.some((e) => e.node.reason === 'REVERSAL'), 'the points of the check-in are reversed');
      assert(history.totalPoints < totalBefore, 'the total went down');
      assertEqual((await gql('query($c: ID!) { checkIn(id: $c) { id } }', { c: p.o1.id }, r.token)).code, 'NOT_FOUND', 'the removed check-in is gone');
      const actioned = (await a('{ adminReports(status: ACTIONED, first: 50) { edges { node { id status resolvedBy } } } }')).adminReports.edges.map((e) => e.node);
      for (const x of [rCheckIn, rComment, rPhoto]) assertEqual(actioned.some((y) => y.id === x.reportId && y.status === 'ACTIONED'), true, 'the report is ACTIONED');
      // Clean-up of the rest.
      await gqlOk('mutation($i: ID!) { deleteCheckIn(input: { checkInId: $i }) { success } }', { i: p.s1.id }, p.s.token);
      await gqlOk('mutation($i: ID!) { deleteCheckIn(input: { checkInId: $i }) { success } }', { i: p.r1.id }, r.token);
    },
  },
  {
    name: 'phase 8: feedback, usage statistics for the window of this phase, the monthly archive reads and the audit log against the writes',
    async run(ctx) {
      const p = ctx.p8;
      const { a, o, r, s } = p;
      const text = `Admin smoke feedback ${r.username}`;
      assertEqual((await gqlOk('mutation($t: String!) { sendFeedback(input: { text: $t, appVersion: "9.9.9-smoke" }) { success } }', { t: text }, r.token)).sendFeedback.success, true, 'sendFeedback');
      const fb = (await a('{ adminFeedback(first: 20) { edges { node { id userId username body appVersion createdAt } } pageInfo { hasNextPage } } }')).adminFeedback.edges.map((e) => e.node);
      const mine = fb.find((x) => x.body === text);
      assert(mine, 'adminFeedback lists the message');
      assertEqual(mine.username, r.username, 'feedback author');
      assertEqual(mine.userId, r.id, 'feedback userId');
      assertEqual(mine.appVersion, '9.9.9-smoke', 'feedback appVersion');
      assertEqual(fb[0].id, mine.id, 'newest feedback first');

      const to = new Date(Date.parse(p.windowFrom) + 3 * 3600 * 1000).toISOString();
      const stats = (await a(
        `query($f: DateTime, $t: DateTime) { adminUsageStats(from: $f, to: $t) { from to users { total verified suspended newInPeriod } checkIns { total inPeriod } activeUsers } }`,
        { f: p.windowFrom, t: to },
      )).adminUsageStats;
      assertEqual(stats.users.newInPeriod, 3, 'three accounts were created in the window (O, R, S)');
      assertEqual(stats.activeUsers, 4, 'active in the window: O, R, S (sessions) and the administrator');
      assertEqual(stats.checkIns.inPeriod, 0, 'every check-in of the window was removed or deleted');
      assert(stats.users.total >= stats.users.verified && stats.users.verified >= 3, 'total and verified counts');
      assertEqual((await gql('{ adminUsageStats(from: "2020-01-01T00:00:00Z", to: "2022-01-01T00:00:00Z") { activeUsers } }', {}, p.admin.token)).errors[0].extensions.fields[0].rule, 'Window', 'a window of more than 366 days');
      const open = (await a('{ adminUsageStats { users { total } checkIns { total } } }')).adminUsageStats;
      assert(open.users.total >= 4 && open.checkIns.total >= 0, 'the default window works');

      // The monthly archive: the shape of the list and the errors; the content is proved on the throwaway backend (Phase 10).
      const closed = (await a('{ adminClosedMonths { month finalizedAt rankedUsers } }')).adminClosedMonths;
      assert(Array.isArray(closed), 'adminClosedMonths is a list');
      assertEqual((await gql('{ adminMonthlyLeaderboard(month: "2001-01") { month { month } } }', {}, p.admin.token)).code, 'NOT_FOUND', 'an unknown month');
      assertEqual((await gql('{ adminMonthlyLeaderboard(month: "2001-13") { month { month } } }', {}, p.admin.token)).errors[0].extensions.fields[0].rule, 'Format', 'a malformed month');

      // The audit log holds exactly the writes of this phase, newest first (reads are not audited, failed writes leave no row).
      const log = (await a(
        `{ adminAuditLog(first: 50) { edges { cursor node { id adminId adminUsername action entityType entityId entityKey before after createdAt } } pageInfo { hasNextPage endCursor } } }`,
      )).adminAuditLog.edges.map((e) => e.node);
      const ownRows = [];
      for (const row of log) {
        if (row.id === p.auditBaseline) break;
        ownRows.push(row);
      }
      assert(p.auditBaseline === null ? ownRows.length === log.length : ownRows.length < log.length, 'the baseline row is within the first 50 rows of the audit log (none on a fresh database)');
      assertEqual(JSON.stringify(ownRows.map((x) => x.action).reverse()), JSON.stringify(p.wrote), 'the audit log has exactly the writes of this phase, in order');
      assert(ownRows.every((x) => x.adminId === p.admin.id && x.adminUsername === 'gezgin.admin'), 'every row names the administrator');
      const suspend = ownRows.find((x) => x.action === 'USER_SUSPEND');
      assertEqual(suspend.entityType, 'USER', 'entity type of a suspension');
      assertEqual(suspend.entityId, s.id, 'entity id of a suspension');
      const cfg = ownRows.filter((x) => x.action === 'CONFIG_UPDATE').reverse();
      assertEqual(cfg[0].entityKey, 'explore.previewSize', 'the configuration key');
      assert(cfg[0].after.includes('3'), 'the new value is in `after`');
      assert(ownRows.every((x) => !`${x.before}${x.after}`.includes(o.email) && !`${x.before}${x.after}`.includes('Spam comment')), 'no email or content text is written to the log');
      const filtered = (await a('query($t: String, $x: String) { adminAuditLog(entityType: $t, action: $x, first: 50) { edges { node { action entityType } } } }', { t: 'POINT_RULE', x: 'POINT_RULE_UPDATE' })).adminAuditLog.edges;
      assert(filtered.length >= 2 && filtered.every((e) => e.node.entityType === 'POINT_RULE'), 'the audit filters');
      const byAdmin = (await a('query($i: ID) { adminAuditLog(adminId: $i, first: 2) { edges { node { adminId } } pageInfo { hasNextPage endCursor } } }', { i: p.admin.id })).adminAuditLog;
      assertEqual(byAdmin.edges.length, 2, 'filter by administrator');
      const page2 = (await a('query($c: String) { adminAuditLog(first: 2, after: $c) { edges { node { id } } } }', { c: byAdmin.pageInfo.endCursor })).adminAuditLog.edges;
      assert(page2.length === 2 && page2.every((e) => !byAdmin.edges.some((x) => x.node.id === e.node.id)), 'the audit log pages');
      assertEqual((await gql('{ adminAuditLog(first: 0) { edges { node { id } } } }', {}, p.admin.token)).code, 'VALIDATION_FAILED', 'first 0');
    },
  },
];

/** The id of a seeded place by exact name (the dev database has the seeded landmarks only). */
async function placeId(token, name) {
  const d = await gqlOk('query($t: String!) { searchPlaces(text: $t) { place { id name } } }', { t: name }, token);
  const hit = d.searchPlaces.find((x) => x.place.name === name);
  assert(hit, `searchPlaces did not find ${name}`);
  return hit.place.id;
}
