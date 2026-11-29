// Shared helpers for the API smoke journey: GraphQL calls, Mailpit, multipart upload, assertions.
import { deflateSync, crc32 } from 'node:zlib';

// The backend under test. The runner points it at the throwaway instance for the time-travel stage (useBackend).
export let BASE = process.env.SMOKE_BASE_URL ?? 'http://127.0.0.1:58080';
export function useBackend(url) {
  BASE = url;
}
export const MAILPIT = process.env.SMOKE_MAILPIT_URL ?? 'http://127.0.0.1:58025';

export class StepFailure extends Error {}

export function fail(message) {
  throw new StepFailure(message);
}

export function assert(condition, message) {
  if (!condition) fail(message);
}

export function assertEqual(actual, expected, what) {
  if (actual !== expected) fail(`${what}: expected ${JSON.stringify(expected)}, got ${JSON.stringify(actual)}`);
}

/** Runs a GraphQL operation. Returns { data, errors, code } where code is the first error's extensions.code. */
export async function gql(query, variables = {}, token = null, extraHeaders = {}) {
  const headers = { 'Content-Type': 'application/json', ...extraHeaders };
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(`${BASE}/graphql`, { method: 'POST', headers, body: JSON.stringify({ query, variables }) });
  const text = await res.text();
  let body;
  try {
    body = JSON.parse(text);
  } catch {
    fail(`GraphQL answered HTTP ${res.status} with a non-JSON body`);
  }
  const errors = body.errors ?? [];
  return { status: res.status, data: body.data ?? null, errors, code: errors[0]?.extensions?.code ?? null };
}

/** Like gql but fails the step when the call returns errors; returns data. */
export async function gqlOk(query, variables = {}, token = null, extraHeaders = {}) {
  const r = await gql(query, variables, token, extraHeaders);
  if (r.errors.length > 0) fail(`unexpected GraphQL error ${r.code ?? '(no code)'}: ${r.errors[0].message}`);
  return r.data;
}

/** The ids of the messages Mailpit holds for one recipient (to remember what a later wait must not return). */
export async function mailIds(recipient) {
  const res = await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:${recipient}`)}`);
  if (!res.ok) return new Set();
  const body = await res.json();
  return new Set((body.messages ?? []).map((m) => m.ID));
}

/**
 * The six-digit code of the newest message to one recipient that is not in `exclude`; retries because mail is sent after commit.
 * Pass the result of mailIds() taken before the action that sends the mail when the recipient has received mail before.
 */
export async function waitForMailCode(recipient, { timeoutMs = 15000, intervalMs = 250, exclude = new Set() } = {}) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    const res = await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:${recipient}`)}`);
    if (res.ok) {
      const body = await res.json();
      for (const message of body.messages ?? []) {
        if (exclude.has(message.ID)) continue;
        const match = /\b(\d{6})\b/.exec(message.Snippet ?? '');
        if (match) return match[1];
      }
    }
    await new Promise((r) => setTimeout(r, intervalMs));
  }
  return fail(`no verification mail for the recipient within ${timeoutMs} ms`);
}

/** A valid 8x8 PNG generated in memory (the server re-encodes every upload to JPEG). */
export function tinyPng() {
  const w = 8;
  const h = 8;
  const raw = Buffer.alloc((w * 3 + 1) * h);
  for (let y = 0; y < h; y++) {
    raw[y * (w * 3 + 1)] = 0;
    for (let x = 0; x < w; x++) {
      const o = y * (w * 3 + 1) + 1 + x * 3;
      raw[o] = 40 + x * 20;
      raw[o + 1] = 120;
      raw[o + 2] = 60 + y * 20;
    }
  }
  const chunk = (type, data) => {
    const len = Buffer.alloc(4);
    len.writeUInt32BE(data.length);
    const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
    const crc = Buffer.alloc(4);
    crc.writeUInt32BE(crc32(body) >>> 0);
    return Buffer.concat([len, body, crc]);
  };
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0);
  ihdr.writeUInt32BE(h, 4);
  ihdr[8] = 8; // bit depth
  ihdr[9] = 2; // RGB
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr),
    chunk('IDAT', deflateSync(raw)),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

/** Uploads an image as multipart part "file". Returns { status, body }. */
export async function uploadMedia(bytes, token, filename = 'smoke.png', type = 'image/png') {
  const form = new FormData();
  form.append('file', new Blob([bytes], { type }), filename);
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  const res = await fetch(`${BASE}/api/media`, { method: 'POST', headers, body: form });
  const text = await res.text();
  let body = null;
  try {
    body = JSON.parse(text);
  } catch {
    /* leave null */
  }
  return { status: res.status, body };
}

/** GET of an absolute URL, with or without a bearer token. */
export async function download(url, token = null) {
  const res = await fetch(url, { headers: token ? { Authorization: `Bearer ${token}` } : {} });
  const bytes = Buffer.from(await res.arrayBuffer());
  return { status: res.status, type: res.headers.get('content-type'), bytes };
}

/** Unique per run so repeated runs against the same database never collide. */
export function uniqueIdentity() {
  const tag = `${Date.now().toString(36)}${Math.floor(Math.random() * 1296).toString(36).padStart(2, '0')}`;
  const username = `smk${tag}`;
  return { username, email: `${username}@smoke.gezgin.local`, password: `Smoke-${tag}-1a` };
}

export const ADMIN_LOGIN = { login: 'gezgin.admin', password: 'DevAdmin-Local-1' };

/** Registers and verifies a fresh user; returns the identity, the access and refresh tokens and the account id. */
export async function signUp(firstName, lastName, { label = 'api-smoke', platform = 'ANDROID' } = {}) {
  const id = uniqueIdentity();
  await gqlOk(
    'mutation($i: RegisterInput!) { register(input: $i) { email } }',
    { i: { firstName, lastName, username: id.username, email: id.email, password: id.password, passwordConfirmation: id.password } },
  );
  const code = await waitForMailCode(id.email);
  const d = await gqlOk(
    'mutation($i: VerifyEmailInput!) { verifyEmail(input: $i) { accessToken refreshToken account { id username } } }',
    { i: { email: id.email, code, device: { label, platform } } },
  );
  const a = d.verifyEmail;
  return { ...id, firstName, lastName, token: a.accessToken, refreshToken: a.refreshToken, id: a.account.id };
}

/** Signs in again and returns the new access and refresh tokens. */
export async function signIn(login, password, label = 'api-smoke') {
  const d = await gqlOk(
    'mutation($i: LoginInput!) { login(input: $i) { accessToken refreshToken account { id username role } } }',
    { i: { login, password, device: { label, platform: 'ANDROID' } } },
  );
  return { token: d.login.accessToken, refreshToken: d.login.refreshToken, id: d.login.account.id, role: d.login.account.role };
}

/** A fresh session of the development administrator (docs/ops/LOCAL_DEV.md). */
export async function adminSession() {
  return signIn(ADMIN_LOGIN.login, ADMIN_LOGIN.password, 'api-smoke admin');
}

/** A JSON REST call with an optional bearer token. Returns { status, body }. */
export async function rest(method, path, token = null, body = undefined) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(`${BASE}${path}`, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  const text = await res.text();
  let parsed = null;
  try {
    parsed = JSON.parse(text);
  } catch {
    /* leave null */
  }
  return { status: res.status, body: parsed };
}

/** The development clock control (dev profile, administrator token): state, set by instant, reset, run the due jobs. */
export const devClock = {
  async get(token) {
    const r = await rest('GET', '/dev/clock', token);
    assertEqual(r.status, 200, 'GET /dev/clock status');
    return r.body;
  },
  async set(token, instant) {
    const r = await rest('POST', '/dev/clock', token, { instant });
    assertEqual(r.status, 200, 'POST /dev/clock status');
    return r.body;
  },
  async reset(token) {
    const r = await rest('POST', '/dev/clock', token, { reset: true });
    assertEqual(r.status, 200, 'POST /dev/clock reset status');
    return r.body;
  },
  async runJobs(token) {
    const r = await rest('POST', '/dev/jobs/run', token);
    assertEqual(r.status, 200, 'POST /dev/jobs/run status');
    return r.body;
  },
};

/** Letters only, derived from a unique username, so a name can be searched without matching earlier runs' users. */
export function letters(username) {
  return username.slice(3).replace(/[0-9]/g, (d) => 'abcdefghij'[Number(d)]);
}
