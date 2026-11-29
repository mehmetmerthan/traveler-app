// Phase 7 journey: explore, the city page, place reads, place and user check-in lists, the visit map and search
// (docs/architecture/TESTING.md section 1.4). Three fresh users: E (public, two places), F (public, one place) and P (private).
// The seeded Istanbul landmarks are the stage (SEED_CATALOG section 3.1: six landmarks in province 34, each with a landmark badge).
import { randomUUID } from 'node:crypto';
import { assert, assertEqual, gql, gqlOk, signUp, tinyPng, uploadMedia } from './lib.mjs';

const SULTANAHMET = { latitude: 41.0054, longitude: 28.9768 };
const POSITION = { ...SULTANAHMET, accuracyMeters: 10 };
const ISTANBUL_NAMES = ['Ayasofya', 'Dolmabahçe Sarayı', 'Galata Kulesi', 'Kız Kulesi', 'Sultanahmet Camii', 'Topkapı Sarayı'];
const PLACE = 'id name provinceCode countryCode grantsBadge viewerVisitCount category { code }';
const NEARBY = `query($p: PositionInput) { exploreSections(position: $p) { kind hasMore places { distanceMeters recentCheckInCount place { ${PLACE} } } } }`;

async function checkIn(u, placeId, caption, photo = false, position = POSITION) {
  const input = { clientRequestId: randomUUID(), placeId, position, caption };
  if (photo) {
    const up = await uploadMedia(tinyPng(), u.token);
    assertEqual(up.status, 201, 'photo upload');
    input.mediaIds = [up.body.id];
  }
  const d = await gqlOk('mutation($i: CreateCheckInInput!) { createCheckIn(input: $i) { checkIn { id place { id } } } }', { i: input }, u.token);
  return d.createCheckIn.checkIn;
}

async function placeIdOf(token, name) {
  const d = await gqlOk('query($t: String!) { searchPlaces(text: $t) { place { id name } } }', { t: name }, token);
  const hit = d.searchPlaces.find((r) => r.place.name === name);
  assert(hit, `searchPlaces did not find ${name}`);
  return hit.place.id;
}

export const steps = [
  {
    name: 'phase 7: three users check in (E: Sultanahmet with a photo and Ayasofya, F: Sultanahmet, P private: Sultanahmet)',
    async run(ctx) {
      const p = (ctx.p7 = {});
      p.e = await signUp('Elif', 'Explorer', { label: 'api-smoke p7 e' });
      p.f = await signUp('Fatih', 'Finder', { label: 'api-smoke p7 f' });
      p.p = await signUp('Pelin', 'Private', { label: 'api-smoke p7 p' });
      await gqlOk('mutation { setProfilePrivacy(input: { isPrivate: true }) { user { isPrivate } } }', {}, p.p.token);
      p.sultanahmet = await placeIdOf(p.e.token, 'Sultanahmet Camii');
      p.ayasofya = await placeIdOf(p.e.token, 'Ayasofya');
      p.checkIns = {
        e1: await checkIn(p.e, p.sultanahmet, 'E at Sultanahmet', true),
        e2: await checkIn(p.e, p.ayasofya, 'E at Ayasofya', false, { latitude: 41.0086, longitude: 28.9802, accuracyMeters: 10 }),
        f1: await checkIn(p.f, p.sultanahmet, 'F at Sultanahmet'),
        p1: await checkIn(p.p, p.sultanahmet, 'P at Sultanahmet'),
      };
      assertEqual(p.checkIns.e1.place.id, p.sultanahmet, 'E check-in place');
    },
  },
  {
    name: 'phase 7: exploreSections with a position (NEARBY by distance, POPULAR counts, BADGE_PLACES) and without one',
    async run(ctx) {
      const { e, sultanahmet, ayasofya } = ctx.p7;
      const d = await gqlOk(NEARBY, { p: SULTANAHMET }, e.token);
      assertEqual(JSON.stringify(d.exploreSections.map((s) => s.kind)), JSON.stringify(['NEARBY', 'POPULAR', 'BADGE_PLACES']), 'section kinds and order');
      const [nearby, popular, badges] = d.exploreSections;
      assertEqual(JSON.stringify(nearby.places.map((x) => x.place.name)), JSON.stringify(['Sultanahmet Camii', 'Ayasofya']), 'NEARBY inside 1000 m, nearest first (BR-2 places.nearbyRadiusMeters)');
      assertEqual(nearby.places[0].distanceMeters, 0, 'distance to the landmark centre');
      assert(nearby.places[1].distanceMeters > 400 && nearby.places[1].distanceMeters < 500, `Ayasofya is about 457 m away, got ${nearby.places[1].distanceMeters}`);
      assertEqual(nearby.hasMore, false, 'NEARBY has no more');
      assertEqual(nearby.places[0].place.viewerVisitCount, 1, 'viewerVisitCount of E at Sultanahmet');
      const hot = popular.places.find((x) => x.place.id === sultanahmet);
      assert(hot && hot.recentCheckInCount >= 2, 'POPULAR lists Sultanahmet with the recent check-ins of E and F');
      assert(popular.places.some((x) => x.place.id === ayasofya), 'POPULAR lists Ayasofya');
      assertEqual(badges.places.length, 10, 'BADGE_PLACES preview size (BR-2 explore.previewSize)');
      assert(badges.hasMore, 'BADGE_PLACES has more than the preview');
      assert(badges.places.every((x) => x.place.grantsBadge), 'every BADGE_PLACES place grants a badge');
      assertEqual(badges.places[0].distanceMeters, 0, 'BADGE_PLACES is ordered by distance when a position is given');

      const none = await gqlOk(NEARBY, {}, e.token);
      assertEqual(JSON.stringify(none.exploreSections.map((s) => s.kind)), JSON.stringify(['POPULAR', 'BADGE_PLACES']), 'no NEARBY without a position');
      assert(none.exploreSections[1].places.every((x) => x.distanceMeters === null), 'no distances without a position');
      const bad = await gql(NEARBY, { p: { latitude: 91, longitude: 0 } }, e.token);
      assertEqual(bad.code, 'VALIDATION_FAILED', 'a position out of range');
    },
  },
  {
    name: 'phase 7: exploreSection paging (cursor, no overlap, last page) and its validation',
    async run(ctx) {
      const { e, sultanahmet } = ctx.p7;
      const q = 'query($k: ExploreSectionKind!, $p: PositionInput, $f: Int, $a: String) { exploreSection(kind: $k, position: $p, first: $f, after: $a) { edges { cursor node { distanceMeters place { id name } } } pageInfo { hasNextPage endCursor } } }';
      const one = (await gqlOk(q, { k: 'NEARBY', p: SULTANAHMET, f: 1 }, e.token)).exploreSection;
      assertEqual(one.edges.length, 1, 'first page size');
      assertEqual(one.edges[0].node.place.id, sultanahmet, 'first NEARBY place');
      assertEqual(one.pageInfo.hasNextPage, true, 'a next page exists');
      const two = (await gqlOk(q, { k: 'NEARBY', p: SULTANAHMET, f: 1, a: one.pageInfo.endCursor }, e.token)).exploreSection;
      assertEqual(two.edges[0].node.place.name, 'Ayasofya', 'second NEARBY place');
      assertEqual(two.pageInfo.hasNextPage, false, 'the last page');
      const seen = new Set();
      let after = null;
      let pages = 0;
      do {
        const page = (await gqlOk(q, { k: 'BADGE_PLACES', p: SULTANAHMET, f: 7, a: after }, e.token)).exploreSection;
        for (const edge of page.edges) {
          assert(!seen.has(edge.node.place.id), `BADGE_PLACES repeats ${edge.node.place.name}`);
          seen.add(edge.node.place.id);
        }
        after = page.pageInfo.hasNextPage ? page.pageInfo.endCursor : null;
        pages += 1;
      } while (after && pages < 40);
      assert(seen.size >= 10, `BADGE_PLACES walks every landmark place, got ${seen.size}`);
      assertEqual((await gql(q, { k: 'POPULAR', f: 0 }, e.token)).code, 'VALIDATION_FAILED', 'first 0');
      assertEqual((await gql(q, { k: 'POPULAR', f: 5, a: 'not-a-cursor' }, e.token)).code, 'VALIDATION_FAILED', 'a bad cursor');
    },
  },
  {
    name: 'phase 7: cities (folded Turkish search, city page, place groups and paging, unknown city)',
    async run(ctx) {
      const { e } = ctx.p7;
      const search = (text) => gqlOk(
        'query($t: String!) { searchCities(text: $t) { edges { node { code name provinceCode countryCode placesCount badge { code } } } } }', { t: text }, e.token,
      );
      for (const text of ['istanbul', 'ISTANBUL', 'İstanbul', 'stanb']) {
        const r = await search(text);
        assert(r.searchCities.edges.some((x) => x.node.code === '34' && x.node.name === 'İstanbul'), `searchCities(${text}) finds İstanbul`);
      }
      const hit = (await search('istanbul')).searchCities.edges.find((x) => x.node.code === '34').node;
      assertEqual(hit.provinceCode, '34', 'provinceCode');
      assertEqual(hit.countryCode, 'TR', 'countryCode');
      assertEqual(hit.placesCount, 6, 'places of İstanbul (SEED_CATALOG 3.1)');
      assertEqual(hit.badge.code, 'CITY_ISTANBUL', 'the city badge');
      assertEqual((await search('zzzzqqqq')).searchCities.edges.length, 0, 'no match');

      const city = (await gqlOk(
        '{ city(code: "34") { code name placesCount badge { code } placeGroups { group placesCount } } }', {}, e.token,
      )).city;
      assertEqual(JSON.stringify(city.placeGroups), JSON.stringify([
        { group: 'LANDMARKS', placesCount: 6 }, { group: 'HISTORIC_TOURIST', placesCount: 0 }, { group: 'OTHER', placesCount: 0 },
      ]), 'place groups');
      const q = 'query($g: CityPlaceGroup!, $f: Int, $a: String) { city(code: "34") { places(group: $g, first: $f, after: $a) { edges { node { id name } } pageInfo { hasNextPage endCursor } } } }';
      const first = (await gqlOk(q, { g: 'LANDMARKS', f: 4 }, e.token)).city.places;
      assertEqual(first.edges.length, 4, 'first page');
      assertEqual(first.pageInfo.hasNextPage, true, 'more');
      const second = (await gqlOk(q, { g: 'LANDMARKS', f: 4, a: first.pageInfo.endCursor }, e.token)).city.places;
      assertEqual(second.pageInfo.hasNextPage, false, 'last page');
      const names = [...first.edges, ...second.edges].map((x) => x.node.name);
      assertEqual(JSON.stringify([...names].sort((a, b) => a.localeCompare(b, 'tr'))), JSON.stringify(ISTANBUL_NAMES), 'the six landmarks, once each');
      assertEqual(JSON.stringify(names), JSON.stringify([...names].sort((a, b) => a.localeCompare(b, 'tr'))), 'ordered by name');
      assertEqual((await gqlOk(q, { g: 'OTHER' }, e.token)).city.places.edges.length, 0, 'an empty group');
      assertEqual((await gql('{ city(code: "zzz") { code } }', {}, e.token)).code, 'NOT_FOUND', 'an unknown city');
      assertEqual((await gql('{ city(code: "") { code } }', {}, e.token)).code, 'VALIDATION_FAILED', 'an empty city code');
    },
  },
  {
    name: 'phase 7: place reads (place, nearbyPlaces with a text filter, searchPlaces with a position) and PLACE_NOT_FOUND',
    async run(ctx) {
      const { e, f, sultanahmet } = ctx.p7;
      const place = (token, id) => gqlOk(
        `query($i: ID!) { place(id: $i) { ${PLACE} viewerFirstVisitAt viewerLastVisitAt obtainableBadges { code } } }`, { i: id }, token,
      );
      const mine = (await place(e.token, sultanahmet)).place;
      assertEqual(mine.viewerVisitCount, 1, 'E visited once');
      assert(mine.viewerFirstVisitAt && mine.viewerLastVisitAt, 'E has visit times');
      assertEqual(JSON.stringify(mine.obtainableBadges.map((b) => b.code).sort()), JSON.stringify(['CITY_ISTANBUL', 'LM_SULTANAHMET']), 'obtainable badges');
      const nobody = await gqlOk('query($i: ID!) { place(id: $i) { viewerVisitCount viewerLastVisitAt } }', { i: ctx.p7.ayasofya }, f.token);
      assertEqual(nobody.place.viewerVisitCount, 0, 'F never visited Ayasofya');
      assertEqual(nobody.place.viewerLastVisitAt, null, 'no last visit for F');
      assertEqual((await gql('query($i: ID!) { place(id: $i) { id } }', { i: randomUUID() }, e.token)).code, 'PLACE_NOT_FOUND', 'an unknown place');
      assertEqual((await gql('{ place(id: "nope") { id } }', {}, e.token)).code, 'VALIDATION_FAILED', 'a malformed place id');

      const near = (await gqlOk(
        'query($p: PositionInput!, $q: String) { nearbyPlaces(position: $p, query: $q, limit: 5) { distanceMeters place { name } } }', { p: SULTANAHMET, q: 'Aya' }, e.token,
      )).nearbyPlaces;
      assertEqual(JSON.stringify(near.map((x) => x.place.name)), JSON.stringify(['Ayasofya']), 'nearbyPlaces with a text filter');
      const searched = (await gqlOk(
        'query($t: String!, $n: PositionInput) { searchPlaces(text: $t, near: $n) { distanceMeters place { name } } }', { t: 'Galata', n: SULTANAHMET }, e.token,
      )).searchPlaces;
      assert(searched.length >= 1 && searched[0].place.name === 'Galata Kulesi', 'searchPlaces finds Galata Kulesi');
      assert(searched[0].distanceMeters > 2000 && searched[0].distanceMeters < 2500, 'with a position the result has its distance');
      assertEqual((await gql('{ searchPlaces(text: "a") { place { id } } }', {}, e.token)).code, 'VALIDATION_FAILED', 'a one-letter text is too short');
    },
  },
  {
    name: 'phase 7: placeCheckIns and userCheckIns by place follow the visibility policy (private content only after acceptance)',
    async run(ctx) {
      const { e, f, p, sultanahmet, checkIns } = ctx.p7;
      const list = (token, placeId) => gqlOk(
        'query($p: ID!) { placeCheckIns(placeId: $p, first: 20) { edges { node { id author { id } caption } } pageInfo { hasNextPage } } }', { p: placeId }, token,
      ).then((d) => d.placeCheckIns.edges.map((x) => x.node.id));
      const ids = async (token) => new Set(await list(token, sultanahmet));
      const asE = await ids(e.token);
      assert(asE.has(checkIns.e1.id) && asE.has(checkIns.f1.id), 'E sees the public check-ins of E and F at the place');
      assert(!asE.has(checkIns.p1.id), 'E does not see the check-in of the private user P');
      const asP = await ids(p.token);
      assert(asP.has(checkIns.p1.id), 'P sees own check-in');
      const hidden = await gqlOk(
        'query($u: ID!, $p: ID!) { userCheckIns(userId: $u, placeId: $p) { edges { node { id } } } user(id: $u) { isContentHidden } }', { u: p.id, p: sultanahmet }, e.token,
      );
      assertEqual(hidden.userCheckIns.edges.length, 0, 'the check-ins of P at the place are hidden from E');
      assertEqual(hidden.user.isContentHidden, true, 'P content is hidden');

      await gqlOk('mutation($u: ID!) { follow(input: { userId: $u }) { user { viewerRelationship } } }', { u: p.id }, e.token);
      assertEqual((await ids(e.token)).has(checkIns.p1.id), false, 'a pending request shows nothing');
      await gqlOk('mutation($u: ID!) { acceptFollowRequest(input: { userId: $u }) { user { id } } }', { u: e.id }, p.token);
      assertEqual((await ids(e.token)).has(checkIns.p1.id), true, 'after the acceptance E sees the check-in of P');
      const mine = await gqlOk(
        'query($u: ID!, $p: ID!) { userCheckIns(userId: $u, placeId: $p) { edges { node { id place { id } } } } }', { u: e.id, p: sultanahmet }, f.token,
      );
      assertEqual(JSON.stringify(mine.userCheckIns.edges.map((x) => x.node.id)), JSON.stringify([checkIns.e1.id]), 'F sees only the Sultanahmet check-in of E');
      assertEqual((await gql('query($p: ID!) { placeCheckIns(placeId: $p) { edges { node { id } } } }', { p: randomUUID() }, e.token)).code, 'PLACE_NOT_FOUND', 'placeCheckIns of an unknown place');
    },
  },
  {
    name: 'phase 7: the visit map (visitedPlaces, visitedRegions) of E, hidden for the private user, then empty after the clean-up',
    async run(ctx) {
      const { e, f, p, checkIns } = ctx.p7;
      const map = (token, userId) => gql(
        `query($u: ID!) { visitedPlaces(userId: $u) { placeId name category visitCount firstVisitAt lastVisitAt }
           visitedRegions(userId: $u) { cities { key name provinceCode placesCount } countries { countryCode name placesCount } } }`, { u: userId }, token,
      );
      const own = (await map(e.token, e.id));
      assertEqual(own.errors.length, 0, 'the visit map of E');
      assertEqual(JSON.stringify(own.data.visitedPlaces.map((v) => v.name).sort()), JSON.stringify(['Ayasofya', 'Sultanahmet Camii']), 'two visited places');
      assert(own.data.visitedPlaces.every((v) => v.visitCount === 1), 'one visit each');
      assertEqual(JSON.stringify(own.data.visitedRegions.cities.map((c) => [c.key, c.placesCount])), JSON.stringify([['34', 2]]), 'one city with two places');
      assertEqual(JSON.stringify(own.data.visitedRegions.countries.map((c) => [c.countryCode, c.placesCount])), JSON.stringify([['TR', 2]]), 'one country');
      const viaF = await map(f.token, e.id);
      assertEqual(viaF.data.visitedPlaces.length, 2, 'a stranger sees the visit map of a public user');
      const priv = await map(f.token, p.id);
      assertEqual(priv.errors.length === 0 ? priv.data.visitedPlaces.length : -1, 0, 'the visit map of the private user is empty for a stranger (BR-12.7)');
      assertEqual(priv.data.visitedRegions.cities.length, 0, 'no cities of the private user');

      // Clean-up: every check-in of this phase is deleted, and the map empties.
      for (const [owner, c] of [[e, checkIns.e1], [e, checkIns.e2], [f, checkIns.f1], [p, checkIns.p1]]) {
        const d = await gqlOk('mutation($i: ID!) { deleteCheckIn(input: { checkInId: $i }) { success } }', { i: c.id }, owner.token);
        assertEqual(d.deleteCheckIn.success, true, 'deleteCheckIn');
      }
      const empty = await map(e.token, e.id);
      assertEqual(empty.data.visitedPlaces.length, 0, 'E has no visited places after the clean-up');
      assertEqual(empty.data.visitedRegions.cities.length, 0, 'E has no cities after the clean-up');
    },
  },
];
