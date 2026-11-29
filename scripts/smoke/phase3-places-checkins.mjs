// Phase 3 journey: places, check-ins, visited places (docs/architecture/TESTING.md section 1.4).
// Uses the seeded landmarks (SEED_CATALOG section 3.1); the dev profile has no place provider key.
import { randomUUID } from 'node:crypto';
import {
  BASE, assert, assertEqual, gql, gqlOk, tinyPng, uploadMedia, download,
} from './lib.mjs';
import { Journey, RESULT_FIELDS, assertResult } from './gamification-model.mjs';

const PLACE = `id name countryCode provinceCode latitude longitude grantsBadge viewerVisitCount
  category { code name iconKey }`;
const CHECKIN = `id caption createdAt editedAt viewerCanEdit viewerCanDelete place { id }
  photos { id url thumbnailUrl width height }`;
const CREATE = `mutation($i: CreateCheckInInput!) { createCheckIn(input: $i) {
  isReplay scoringEligible nonScoringReason
  points { total lines { reason amount } }
  ${RESULT_FIELDS}
  checkIn { ${CHECKIN} } } }`;
const JOURNAL = 'query($u: ID!) { userCheckIns(userId: $u) { edges { node { id } } } }';

// Sultanahmet landmark centre; the device position is a few meters off it, inside the 250 m zone.
const SULTANAHMET = { latitude: 41.0054, longitude: 28.9768 };
const DEVICE = { latitude: 41.00545, longitude: 28.97687, accuracyMeters: 12.345 };

export const steps = [
  {
    name: 'phase 3: sign in again (a live session for the journey)',
    async run(ctx) {
      const d = await gqlOk(
        'mutation($i: LoginInput!) { login(input: $i) { accessToken account { id username } } }',
        { i: { login: ctx.user.username, password: ctx.user.password, device: { label: 'api-smoke p3', platform: 'ANDROID' } } },
      );
      ctx.p3 = { token: d.login.accessToken, userId: d.login.account.id };
      assertEqual(d.login.account.username, ctx.user.username, 'login username');
    },
  },
  {
    name: 'placeCategories returns the 16 categories and checkInRules positive limits',
    async run(ctx) {
      const d = await gqlOk('{ placeCategories { code name iconKey } checkInRules { maxPhotos captionMaxLength maxUploadBytes } }', {}, ctx.p3.token);
      assertEqual(d.placeCategories.length, 16, 'category count');
      assert(d.placeCategories.every((c) => c.name && c.iconKey), 'a category lacks name or iconKey');
      const r = d.checkInRules;
      assert(r.maxPhotos > 0 && r.captionMaxLength > 0 && r.maxUploadBytes > 0, 'checkInRules limits are not positive');
    },
  },
  {
    name: 'nearbyPlaces at the Sultanahmet position lists the landmark first',
    async run(ctx) {
      const d = await gqlOk(
        `query($p: PositionInput!) { nearbyPlaces(position: $p, limit: 5) { distanceMeters place { ${PLACE} } } }`,
        { p: SULTANAHMET }, ctx.p3.token,
      );
      const first = d.nearbyPlaces[0];
      assert(first, 'nearbyPlaces returned nothing');
      assert(first.place.name.includes('Sultanahmet'), `first nearby place is ${first.place.name}`);
      assert(first.distanceMeters <= 1, `landmark distance is ${first.distanceMeters} m, expected about 0`);
      assertEqual(first.place.grantsBadge, true, 'landmark grantsBadge');
      assertEqual(first.place.category.code, 'PLACE_OF_WORSHIP', 'landmark category');
      assertEqual(first.place.provinceCode, '34', 'landmark provinceCode');
      ctx.p3.place = first.place;
    },
  },
  {
    name: 'searchPlaces finds landmarks by text; place(id) shows viewerVisitCount 0',
    async run(ctx) {
      const t = ctx.p3.token;
      const q = 'query($t: String!) { searchPlaces(text: $t) { distanceMeters place { id name } } }';
      const s = await gqlOk(q, { t: 'Sultanahmet' }, t);
      assert(s.searchPlaces.some((r) => r.place.id === ctx.p3.place.id), 'searchPlaces did not return the Sultanahmet landmark');
      const far = await gqlOk(q, { t: 'Anıtkabir' }, t);
      const other = far.searchPlaces.find((r) => r.place.name.includes('Anıtkabir'));
      assert(other, 'searchPlaces did not return the Anıtkabir landmark');
      ctx.p3.farPlaceId = other.place.id;
      const p = await gqlOk(
        'query($id: ID!) { place(id: $id) { id viewerVisitCount viewerFirstVisitAt viewerLastVisitAt } }',
        { id: ctx.p3.place.id }, t,
      );
      assertEqual(p.place.viewerVisitCount, 0, 'viewerVisitCount before any check-in');
      assertEqual(p.place.viewerLastVisitAt, null, 'viewerLastVisitAt before any check-in');
    },
  },
  {
    name: 'createCheckIn at the landmark with a photo; the device position is never returned',
    async run(ctx) {
      const t = ctx.p3.token;
      const up = await uploadMedia(tinyPng(), t);
      assertEqual(up.status, 201, 'photo upload status');
      ctx.p3.media1 = up.body.id;
      ctx.p3.request1 = randomUUID();
      ctx.p3.input1 = {
        clientRequestId: ctx.p3.request1, placeId: ctx.p3.place.id, position: DEVICE,
        caption: 'Smoke visit', mediaIds: [ctx.p3.media1],
      };
      const res = await fetch(`${BASE}/graphql`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${t}` },
        body: JSON.stringify({ query: CREATE, variables: { i: ctx.p3.input1 } }),
      });
      const text = await res.text();
      for (const secret of ['41.00545', '28.97687', '12.345']) {
        assert(!text.includes(secret), `the response contains a device position value ${secret} (BR-3.11)`);
      }
      const body = JSON.parse(text);
      assert(!body.errors, `createCheckIn failed: ${body.errors?.[0]?.extensions?.code}`);
      const r = body.data.createCheckIn;
      assertEqual(r.isReplay, false, 'isReplay');
      assertEqual(r.scoringEligible, true, 'scoringEligible');
      assertEqual(r.nonScoringReason, null, 'nonScoringReason');
      // Phase 5 (SEED_CATALOG sections 2, 3 and 5, via gamification-model.mjs): CHECKIN_BASE 10, CHECKIN_WITH_PHOTO 5,
      // FIRST_VISIT_PLACE 15, FIRST_VISIT_CITY 50, FIRST_VISIT_COUNTRY 100; the badges LM_SULTANAHMET, CITY_ISTANBUL and
      // ACH_FIRST_STEP, 50 each on one BADGE_STANDARD line (the badge points are part of points.total); the challenge
      // BADGE_COMPLETION (3 badges, 150) completes; the other active challenges report their first progress.
      ctx.p3.journey = new Journey();
      const expected = ctx.p3.journey.record('SULTANAHMET', true, r.checkIn.createdAt);
      assertEqual(expected.total, 480, 'model total of the first check-in (180 + 150 + 150)');
      assertResult(r, expected, 'first check-in');
      assertEqual(r.checkIn.caption, 'Smoke visit', 'caption');
      assertEqual(r.checkIn.photos.length, 1, 'photo count');
      assertEqual(r.checkIn.photos[0].id, ctx.p3.media1, 'photo id');
      assertEqual(r.checkIn.place.id, ctx.p3.place.id, 'check-in place');
      assertEqual(r.checkIn.viewerCanEdit, true, 'viewerCanEdit');
      ctx.p3.c1 = r.checkIn;
    },
  },
  {
    name: 'createCheckIn replay with the same clientRequestId creates nothing',
    async run(ctx) {
      const t = ctx.p3.token;
      const d = await gqlOk(CREATE, { i: ctx.p3.input1 }, t);
      assertEqual(d.createCheckIn.isReplay, true, 'isReplay on replay');
      assertEqual(d.createCheckIn.checkIn.id, ctx.p3.c1.id, 'replayed check-in id');
      assertEqual(d.createCheckIn.points.total, 480, 'a replay shows the stored points total (BR-3.2)');
      assertEqual(JSON.stringify(d.createCheckIn.newBadges.map((b) => b.code)), JSON.stringify(['LM_SULTANAHMET', 'CITY_ISTANBUL', 'ACH_FIRST_STEP']), 'a replay shows the stored badges');
      assertEqual(d.createCheckIn.completedChallenges.length, 1, 'a replay shows the stored completed challenge');
      const j = await gqlOk(JOURNAL, { u: ctx.p3.userId }, t);
      assertEqual(j.userCheckIns.edges.length, 1, 'journal entries after replay');
    },
  },
  {
    name: 'TOO_FAR_FROM_PLACE and LOCATION_INACCURATE are typed errors with details',
    async run(ctx) {
      const t = ctx.p3.token;
      const far = await gql(CREATE, {
        i: { clientRequestId: randomUUID(), placeId: ctx.p3.farPlaceId, position: DEVICE },
      }, t);
      assertEqual(far.code, 'TOO_FAR_FROM_PLACE', 'check-in far from the place');
      const ext = far.errors[0].extensions;
      assert(Number.isFinite(ext.distanceMeters) && ext.distanceMeters > 100000, `distanceMeters detail: ${ext.distanceMeters}`);
      assert(Number.isFinite(ext.allowedMeters) && ext.allowedMeters > 0, `allowedMeters detail: ${ext.allowedMeters}`);
      assert(ext.distanceMeters > ext.allowedMeters, 'distanceMeters must exceed allowedMeters');
      const bad = await gql(CREATE, {
        i: { clientRequestId: randomUUID(), placeId: ctx.p3.place.id, position: { ...DEVICE, accuracyMeters: 1000000 } },
      }, t);
      assertEqual(bad.code, 'LOCATION_INACCURATE', 'check-in with a poor accuracy');
      const limit = bad.errors[0].extensions.maxAccuracyMeters;
      assert(Number.isFinite(limit) && limit > 0 && limit < 1000000, `maxAccuracyMeters detail: ${limit}`);
      const j = await gqlOk(JOURNAL, { u: ctx.p3.userId }, t);
      assertEqual(j.userCheckIns.edges.length, 1, 'rejected check-ins must not be saved');
    },
  },
  {
    name: 'second check-in at the same place is saved without scoring (SAME_PLACE_COOLDOWN)',
    async run(ctx) {
      ctx.p3.request2 = randomUUID();
      const d = await gqlOk(CREATE, {
        i: { clientRequestId: ctx.p3.request2, placeId: ctx.p3.place.id, position: DEVICE, caption: 'Second visit' },
      }, ctx.p3.token);
      const r = d.createCheckIn;
      assertEqual(r.isReplay, false, 'isReplay');
      assertEqual(r.scoringEligible, false, 'scoringEligible within the cooldown (BR-3.8)');
      assertEqual(r.nonScoringReason, 'SAME_PLACE_COOLDOWN', 'nonScoringReason');
      // BR-1.5: a check-in inside the cooldown earns nothing, no badge and moves no challenge.
      assertResult(r, ctx.p3.journey.record('SULTANAHMET', false, r.checkIn.createdAt), 'second check-in (cooldown)');
      assertEqual(r.points.total, 0, 'points total');
      assertEqual(r.points.lines.length, 0, 'points lines');
      assert(r.newBadges.length === 0 && r.completedChallenges.length === 0 && r.challengeProgress.length === 0,
        'a cooldown check-in earns no badge and changes no challenge (BR-1.5)');
      assert(r.checkIn.id !== ctx.p3.c1.id, 'the second check-in reuses the first id');
      ctx.p3.c2 = r.checkIn;
    },
  },
  {
    name: 'place, visitedPlaces and visitedRegions reflect two visits',
    async run(ctx) {
      const t = ctx.p3.token;
      const p = await gqlOk('query($id: ID!) { place(id: $id) { viewerVisitCount viewerFirstVisitAt viewerLastVisitAt } }',
        { id: ctx.p3.place.id }, t);
      assertEqual(p.place.viewerVisitCount, 2, 'viewerVisitCount');
      assert(p.place.viewerFirstVisitAt && p.place.viewerLastVisitAt, 'visit timestamps are missing');
      const v = await gqlOk(
        `query($u: ID!) { visitedPlaces(userId: $u) { placeId name category visitCount firstVisitAt lastVisitAt }
          visitedRegions(userId: $u) { cities { key provinceCode countryCode placesCount } countries { countryCode placesCount } } }`,
        { u: ctx.p3.userId }, t,
      );
      assertEqual(v.visitedPlaces.length, 1, 'visitedPlaces entries');
      assertEqual(v.visitedPlaces[0].placeId, ctx.p3.place.id, 'visitedPlaces placeId');
      assertEqual(v.visitedPlaces[0].visitCount, 2, 'visitedPlaces visitCount');
      const city = v.visitedRegions.cities.find((c) => c.provinceCode === '34');
      assert(city, 'visitedRegions has no Istanbul (34)');
      assertEqual(city.placesCount, 1, 'Istanbul placesCount');
      const country = v.visitedRegions.countries.find((c) => c.countryCode === 'TR');
      assert(country, 'visitedRegions has no country TR');
    },
  },
  {
    name: 'updateCheckIn changes the caption; the check-in photo needs the token',
    async run(ctx) {
      const t = ctx.p3.token;
      const d = await gqlOk(
        `mutation($i: UpdateCheckInInput!) { updateCheckIn(input: $i) { checkIn { ${CHECKIN} } } }`,
        { i: { checkInId: ctx.p3.c1.id, caption: 'Edited smoke visit' } }, t,
      );
      assert(d.updateCheckIn.checkIn.editedAt, 'editedAt is not set after an edit');
      assertEqual(d.updateCheckIn.checkIn.caption, 'Edited smoke visit', 'caption in the update payload');
      assertEqual(d.updateCheckIn.checkIn.photos.length, 1, 'photos stay when only the caption changes');
      const r = await gqlOk(`query($id: ID!) { checkIn(id: $id) { ${CHECKIN} } }`, { id: ctx.p3.c1.id }, t);
      assertEqual(r.checkIn.caption, 'Edited smoke visit', 'caption read back');
      const photo = r.checkIn.photos[0];
      ctx.p3.photoUrl = photo.url;
      const withToken = await download(photo.url, t);
      assertEqual(withToken.status, 200, 'check-in photo download with token');
      assert(withToken.bytes.length > 0, 'check-in photo body is empty');
      const without = await download(photo.url);
      assertEqual(without.status, 401, 'check-in photo download without token');
    },
  },
  {
    name: 'deleteCheckIn removes the check-in, its photo and its replay',
    async run(ctx) {
      const t = ctx.p3.token;
      const del = await gqlOk(
        'mutation($i: DeleteCheckInInput!) { deleteCheckIn(input: $i) { success } }',
        { i: { checkInId: ctx.p3.c1.id } }, t,
      );
      assertEqual(del.deleteCheckIn.success, true, 'deleteCheckIn success');
      const gone = await gql('query($id: ID!) { checkIn(id: $id) { id } }', { id: ctx.p3.c1.id }, t);
      assertEqual(gone.code, 'NOT_FOUND', 'checkIn after delete');
      const photo = await download(ctx.p3.photoUrl, t);
      assert(photo.status !== 200, `the deleted check-in photo still serves (HTTP ${photo.status}, D-060)`);
      const replay = await gql(CREATE, { i: ctx.p3.input1 }, t);
      assertEqual(replay.code, 'NOT_FOUND', 'replay of a deleted check-in (D-060)');
      const v = await gqlOk('query($u: ID!) { visitedPlaces(userId: $u) { visitCount } }', { u: ctx.p3.userId }, t);
      assertEqual(v.visitedPlaces.length, 1, 'visitedPlaces entries after one delete');
      assertEqual(v.visitedPlaces[0].visitCount, 1, 'visitCount after one delete');
    },
  },
  {
    name: 'deleting the second check-in empties visitedPlaces and the journal',
    async run(ctx) {
      const t = ctx.p3.token;
      await gqlOk('mutation($i: DeleteCheckInInput!) { deleteCheckIn(input: $i) { success } }',
        { i: { checkInId: ctx.p3.c2.id } }, t);
      const v = await gqlOk(
        `query($u: ID!) { visitedPlaces(userId: $u) { placeId }
          userCheckIns(userId: $u) { edges { node { id } } } }`,
        { u: ctx.p3.userId }, t,
      );
      assertEqual(v.visitedPlaces.length, 0, 'visitedPlaces after deleting everything');
      assertEqual(v.userCheckIns.edges.length, 0, 'userCheckIns after deleting everything');
    },
  },
];
