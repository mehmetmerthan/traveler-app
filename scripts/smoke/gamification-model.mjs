// Expected gamification outcomes for the API smoke (Phase 3 and Phase 5 modules).
// A tiny model of what the backend must award for a journey of check-ins at seeded landmarks. Every number comes from
// docs/product/SEED_CATALOG.md (the section is cited at each constant); the amounts are the seeded defaults of the dev profile.
// No check-in here is ever far from the previous one, so BR-3.9 (implausible travel) never applies.
import { assertEqual } from './lib.mjs';

/** SEED_CATALOG section 2: point rule amounts. */
export const POINTS = {
  CHECKIN_BASE: 10,
  CHECKIN_WITH_PHOTO: 5,
  FIRST_VISIT_PLACE: 15,
  FIRST_VISIT_CITY: 50,
  FIRST_VISIT_COUNTRY: 100,
  BADGE_STANDARD: 50,
};

/** Order of the lines of a check-in result: the order of the PointReason enum (API_CONTRACT section 11). */
export const REASON_ORDER = [
  'CHECKIN_BASE', 'CHECKIN_WITH_PHOTO', 'FIRST_VISIT_PLACE', 'FIRST_VISIT_CITY', 'FIRST_VISIT_COUNTRY',
  'BADGE_STANDARD', 'BADGE_SPECIAL', 'CHALLENGE_COMPLETED',
];

/** SEED_CATALOG section 3.1 (landmark badges): code, name, category, position; section 3.2 gives CITY_ISTANBUL for province 34. */
export const LANDMARKS = {
  SULTANAHMET: { badge: 'LM_SULTANAHMET', find: 'Sultanahmet', category: 'PLACE_OF_WORSHIP', latitude: 41.0054, longitude: 28.9768 },
  TOPKAPI: { badge: 'LM_TOPKAPI', find: 'Topkap', category: 'HISTORIC_SITE', latitude: 41.013, longitude: 28.984 },
  AYASOFYA: { badge: 'LM_AYASOFYA', find: 'Ayasofya', category: 'HISTORIC_SITE', latitude: 41.0086, longitude: 28.9802 },
  GALATA: { badge: 'LM_GALATA', find: 'Galata', category: 'HISTORIC_SITE', latitude: 41.0256, longitude: 28.9741 },
  KIZ_KULESI: { badge: 'LM_KIZ_KULESI', find: 'Kız Kulesi', category: 'HISTORIC_SITE', latitude: 41.0211, longitude: 29.0041 },
  DOLMABAHCE: { badge: 'LM_DOLMABAHCE', find: 'Dolmabah', category: 'MUSEUM', latitude: 41.0392, longitude: 29.0005 },
};
export const CITY_BADGE_ISTANBUL = 'CITY_ISTANBUL';
export const FIRST_STEP_BADGE = 'ACH_FIRST_STEP'; // SEED_CATALOG section 3.3, rule FIRST_CHECKIN
export const CATALOG_ORDER = [...Object.values(LANDMARKS).map((l) => l.badge), CITY_BADGE_ISTANBUL, FIRST_STEP_BADGE];

const HISTORIC = ['HISTORIC_SITE', 'ANCIENT_CITY', 'MONUMENT'];
const NATURE = ['NATURAL_SITE', 'PARK'];

/** SEED_CATALOG section 5: the twelve monthly templates. `tr` and `en` are the names a title starts with. */
export const TEMPLATES = [
  { code: 'NIGHT_TRAVELER', tr: 'Gece Gezgini', en: 'Night Traveler', type: 'CHECKINS_IN_HOURS', target: 3, from: 21, to: 6, reward: 100 },
  { code: 'DAY_TRAVELER', tr: 'Gündüz Gezgini', en: 'Day Traveler', type: 'CHECKINS_IN_HOURS', target: 5, from: 6, to: 18, reward: 75 },
  { code: 'PHOTO_CHECKIN', tr: 'Fotoğraflı Check-in', en: 'Photo Check-in', type: 'PHOTO_CHECKINS', target: 5, reward: 75 },
  { code: 'MARATHON_3', tr: '3 Günlük Maraton', en: '3-Day Marathon', type: 'CONSECUTIVE_DAYS', target: 3, reward: 100 },
  { code: 'BADGE_COMPLETION', tr: 'Rozet Tamamlama', en: 'Badge Completion', type: 'BADGES_EARNED', target: 3, reward: 150 },
  { code: 'WEEKEND_TRAVELER', tr: 'Hafta Sonu Gezgini', en: 'Weekend Traveler', type: 'WEEKEND_CHECKINS', target: 4, reward: 75 },
  { code: 'MUSEUM_EXPLORER', tr: 'Müze Kaşifi', en: 'Museum Explorer', type: 'CATEGORY_DISTINCT_PLACES', target: 3, categories: ['MUSEUM'], reward: 100 },
  { code: 'HISTORIC_HUNTER', tr: 'Tarihi Mekân Avcısı', en: 'Historic Site Hunter', type: 'CATEGORY_DISTINCT_PLACES', target: 5, categories: HISTORIC, reward: 125 },
  { code: 'MARATHON_7', tr: '7 Günlük Maraton', en: '7-Day Marathon', type: 'CONSECUTIVE_DAYS', target: 7, reward: 250 },
  { code: 'NEW_CITIES', tr: 'Yeni Şehirler', en: 'New Cities', type: 'NEW_CITIES', target: 2, reward: 150 },
  { code: 'NATURE_EXPLORER', tr: 'Doğa Kaşifi', en: 'Nature Explorer', type: 'CATEGORY_DISTINCT_PLACES', target: 3, categories: NATURE, reward: 100 },
  { code: 'MONTHLY_20', tr: 'Aylık 20 Check-in', en: '20 Check-ins This Month', type: 'TOTAL_CHECKINS', target: 20, reward: 200 },
];

/** The template code of a challenge title ("<name> — <month> <year>"), or null. */
export function templateOf(title) {
  const t = TEMPLATES.find((x) => title.startsWith(`${x.tr} `) || title.startsWith(`${x.en} `));
  return t ? t.code : null;
}

const APP_ZONE = 'Europe/Istanbul'; // application.yml: the app time zone

/** The calendar parts of an instant in the app time zone. */
export function appParts(iso) {
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: APP_ZONE, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', hourCycle: 'h23', weekday: 'short',
  }).formatToParts(new Date(iso));
  const get = (type) => parts.find((p) => p.type === type).value;
  return { day: `${get('year')}-${get('month')}-${get('day')}`, month: `${get('year')}-${get('month')}`, hour: Number(get('hour')), weekday: get('weekday') };
}

function inHours(hour, from, to) {
  return from < to ? hour >= from && hour < to : hour >= from || hour < to;
}

function longestRun(days) {
  const sorted = [...new Set(days)].sort();
  let best = 0;
  let run = 0;
  let previous = null;
  for (const day of sorted) {
    run = previous && Math.round((Date.parse(`${day}T00:00:00Z`) - Date.parse(`${previous}T00:00:00Z`)) / 86400000) === 1 ? run + 1 : 1;
    best = Math.max(best, run);
    previous = day;
  }
  return best;
}

/**
 * One user's journey. record(landmark, photo, createdAt) predicts the result of the next check-in; remove(index) predicts the
 * reversal of a deletion. Rows of the ledger are kept as strings "REASON:amount[:badge code]" per check-in, newest check-in last.
 */
export class Journey {
  constructor() {
    this.checkIns = []; // { landmark, photo, createdAt, scoring, deleted, rows }
    this.badges = []; // codes in the order earned
    this.completed = []; // template codes in the order completed
    this.completedRows = []; // ledger rows of completions: { code, amount }
  }

  live() {
    return this.checkIns.filter((c) => !c.deleted);
  }

  scoringLive() {
    return this.live().filter((c) => c.scoring);
  }

  /** The current progress { templateCode: number } over the live scoring check-ins, capped at the target (BR-9.7). */
  progress() {
    const cin = this.scoringLive();
    const cap = (t, n) => Math.min(n, t.target);
    const places = (cats) => new Set(cin.filter((c) => cats.includes(LANDMARKS[c.landmark].category)).map((c) => c.landmark)).size;
    const out = {};
    for (const t of TEMPLATES) {
      let n;
      switch (t.type) {
        case 'CHECKINS_IN_HOURS': n = cin.filter((c) => inHours(appParts(c.createdAt).hour, t.from, t.to)).length; break;
        case 'PHOTO_CHECKINS': n = cin.filter((c) => c.photo).length; break;
        case 'CONSECUTIVE_DAYS': n = longestRun(cin.map((c) => appParts(c.createdAt).day)); break;
        case 'BADGES_EARNED': n = this.badges.length; break;
        case 'WEEKEND_CHECKINS': n = cin.filter((c) => ['Sat', 'Sun'].includes(appParts(c.createdAt).weekday)).length; break;
        case 'CATEGORY_DISTINCT_PLACES': n = places(t.categories); break;
        case 'NEW_CITIES': n = cin.length > 0 ? 1 : 0; break; // every landmark of the journey is in Istanbul
        case 'TOTAL_CHECKINS': n = cin.length; break;
        default: throw new Error(`unknown rule ${t.type}`);
      }
      out[t.code] = cap(t, n);
    }
    return out;
  }

  /** Predicts the result of a new check-in at `landmark` at `createdAt` (ISO), then records it. */
  record(landmark, photo, createdAt) {
    // BR-3.8: a second check-in at the same place (deleted ones included) inside 12 h is saved without scoring; the journeys are short.
    const cooldown = this.checkIns.some((c) => c.landmark === landmark);
    const firstEver = this.checkIns.length === 0; // the first check-in is the first visit of the city and of the country
    const firstScoring = !this.checkIns.some((c) => c.scoring);
    const entry = { landmark, photo, createdAt, scoring: !cooldown, deleted: false, rows: [] };
    if (cooldown) {
      this.checkIns.push(entry);
      return { scoring: false, lines: [], total: 0, newBadges: [], completed: [], progress: {} };
    }
    const lines = {};
    const add = (reason, amount) => { lines[reason] = (lines[reason] ?? 0) + amount; };
    const row = (reason, amount, detail) => entry.rows.push(detail ? `${reason}:${amount}:${detail}` : `${reason}:${amount}`);
    add('CHECKIN_BASE', POINTS.CHECKIN_BASE);
    row('CHECKIN_BASE', POINTS.CHECKIN_BASE);
    if (photo) {
      add('CHECKIN_WITH_PHOTO', POINTS.CHECKIN_WITH_PHOTO);
      row('CHECKIN_WITH_PHOTO', POINTS.CHECKIN_WITH_PHOTO);
    }
    add('FIRST_VISIT_PLACE', POINTS.FIRST_VISIT_PLACE);
    row('FIRST_VISIT_PLACE', POINTS.FIRST_VISIT_PLACE);
    if (firstEver) {
      add('FIRST_VISIT_CITY', POINTS.FIRST_VISIT_CITY);
      row('FIRST_VISIT_CITY', POINTS.FIRST_VISIT_CITY);
      add('FIRST_VISIT_COUNTRY', POINTS.FIRST_VISIT_COUNTRY);
      row('FIRST_VISIT_COUNTRY', POINTS.FIRST_VISIT_COUNTRY);
    }
    const before = this.progress();
    this.checkIns.push(entry);
    // Badges (BR-7.4): the landmark of the place, the city, and the first scoring check-in; in catalog order.
    const newBadges = [LANDMARKS[landmark].badge, CITY_BADGE_ISTANBUL, FIRST_STEP_BADGE]
      .filter((code) => !this.badges.includes(code) && (code !== FIRST_STEP_BADGE || firstScoring));
    newBadges.sort((a, b) => CATALOG_ORDER.indexOf(a) - CATALOG_ORDER.indexOf(b));
    for (const code of newBadges) {
      this.badges.push(code);
      add('BADGE_STANDARD', POINTS.BADGE_STANDARD);
      row('BADGE_STANDARD', POINTS.BADGE_STANDARD, code);
    }
    // Challenges (BR-9): completed once; the others report a changed progress.
    const after = this.progress();
    const completed = [];
    const progress = {};
    for (const t of TEMPLATES) {
      if (this.completed.includes(t.code)) continue;
      if (after[t.code] >= t.target) {
        completed.push(t.code);
        this.completed.push(t.code);
        add('CHALLENGE_COMPLETED', t.reward);
        row('CHALLENGE_COMPLETED', t.reward, t.code);
      } else if (after[t.code] !== before[t.code]) {
        progress[t.code] = after[t.code];
      }
    }
    // The ledger has one row per badge but the result has one line per reason.
    const resultLines = REASON_ORDER.filter((r) => lines[r] !== undefined).map((reason) => ({ reason, amount: lines[reason] }));
    const total = resultLines.reduce((sum, l) => sum + l.amount, 0);
    return { scoring: true, lines: resultLines, total, newBadges, completed, progress };
  }

  /** The ledger rows ("REASON:amount[:detail]") the journey wrote, newest check-in first, one group per check-in with rows. */
  historyGroups() {
    const groups = [];
    for (const c of this.checkIns) if (c.rows.length > 0) groups.push([...c.rows]);
    for (const r of this.reversals ?? []) if (r.length > 0) groups.push([...r]);
    return groups.reverse();
  }

  /** Total points after everything recorded so far, reversals included. */
  total() {
    return this.historyGroups().flat().reduce((sum, row) => sum + Number(row.split(':')[1]), 0);
  }

  /** Predicts the reversal rows of deleting the live check-in at `index` (BR-6.3); returns them as "REVERSAL:-n:reason". */
  remove(index) {
    const c = this.checkIns[index];
    const rows = [];
    for (const row of c.rows) {
      const [reason, amount] = row.split(':');
      if (reason === 'CHECKIN_BASE' || reason === 'CHECKIN_WITH_PHOTO') rows.push(`REVERSAL:-${amount}:${reason}`);
    }
    c.deleted = true;
    const live = this.live();
    if (!live.some((x) => x.landmark === c.landmark) && this.checkIns.some((x) => x.landmark === c.landmark && x.rows.some((r) => r.startsWith('FIRST_VISIT_PLACE')))) {
      rows.push(`REVERSAL:-${POINTS.FIRST_VISIT_PLACE}:FIRST_VISIT_PLACE`);
    }
    if (live.length === 0 && this.checkIns.some((x) => x.rows.some((r) => r.startsWith('FIRST_VISIT_CITY')))) {
      rows.push(`REVERSAL:-${POINTS.FIRST_VISIT_CITY}:FIRST_VISIT_CITY`);
      rows.push(`REVERSAL:-${POINTS.FIRST_VISIT_COUNTRY}:FIRST_VISIT_COUNTRY`);
    }
    (this.reversals ??= []).push(rows);
    return rows;
  }

  /** The progress the active challenges show now: completed ones are not active, a recount never reaches the target (BR-6.6). */
  activeProgress() {
    const p = this.progress();
    const out = {};
    for (const t of TEMPLATES) {
      if (this.completed.includes(t.code)) continue;
      out[t.code] = t.type === 'BADGES_EARNED' ? p[t.code] : Math.min(p[t.code], t.target - 1);
    }
    return out;
  }

  /** The figures of BR-21.1 over the live check-ins. */
  statistics() {
    const live = this.live();
    const places = new Map();
    for (const c of live) {
      const p = places.get(c.landmark) ?? { count: 0, last: '' };
      p.count += 1;
      p.last = c.createdAt > p.last ? c.createdAt : p.last;
      places.set(c.landmark, p);
    }
    const ranked = [...places.entries()].sort((a, b) => b[1].count - a[1].count || (b[1].last > a[1].last ? 1 : -1));
    const categories = new Map();
    for (const landmark of places.keys()) {
      const cat = LANDMARKS[landmark].category;
      categories.set(cat, (categories.get(cat) ?? 0) + 1);
    }
    return {
      totalCheckIns: live.length,
      uniquePlaces: places.size,
      cities: live.length > 0 ? 1 : 0,
      countries: live.length > 0 ? 1 : 0,
      mostVisited: ranked[0] ? { landmark: ranked[0][0], count: ranked[0][1].count } : null,
      streak: longestRun(live.map((c) => appParts(c.createdAt).day)),
      categories: [...categories.entries()].sort((a, b) => b[1] - a[1] || (a[0] < b[0] ? -1 : 1)).map(([category, placesCount]) => ({ category, placesCount })),
    };
  }
}

/** The reward fields of a createCheckIn result that the smoke compares. */
export const RESULT_FIELDS = `points { total lines { reason amount } } newBadges { code }
  completedChallenges { title current target status rewardPoints } challengeProgress { title current target status }`;

/** Compares the reward part of a createCheckIn result with what Journey.record predicted (exact, never "at least"). */
export function assertResult(r, exp, what) {
  assertEqual(JSON.stringify(r.points.lines), JSON.stringify(exp.lines), `${what}: points lines`);
  assertEqual(r.points.total, exp.total, `${what}: points total`);
  assertEqual(JSON.stringify(r.newBadges.map((b) => b.code)), JSON.stringify(exp.newBadges), `${what}: newBadges`);
  const completed = r.completedChallenges.map((c) => templateOf(c.title));
  assertEqual(JSON.stringify(completed), JSON.stringify(exp.completed), `${what}: completedChallenges`);
  for (const c of r.completedChallenges) {
    assertEqual(c.status, 'COMPLETED', `${what}: completed challenge status`);
    assertEqual(c.current, c.target, `${what}: completed challenge progress`);
    assertEqual(c.rewardPoints, TEMPLATES.find((t) => t.code === templateOf(c.title)).reward, `${what}: completed challenge reward`);
  }
  const progress = {};
  for (const c of r.challengeProgress) {
    assertEqual(c.status, 'ACTIVE', `${what}: a challenge in progress is ACTIVE`);
    progress[templateOf(c.title)] = c.current;
  }
  const sorted = (o) => JSON.stringify(Object.entries(o).sort((a, b) => (a[0] < b[0] ? -1 : 1)));
  assertEqual(sorted(progress), sorted(exp.progress), `${what}: challengeProgress`);
  assertEqual(r.challengeProgress.length, Object.keys(exp.progress).length, `${what}: challengeProgress entries`);
}
