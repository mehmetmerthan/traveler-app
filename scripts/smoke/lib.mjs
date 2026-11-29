// Shared helpers for the API smoke journey: GraphQL calls, Mailpit, multipart upload, assertions.
import { deflateSync, crc32 } from 'node:zlib';

export const BASE = process.env.SMOKE_BASE_URL ?? 'http://127.0.0.1:58080';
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
export async function gql(query, variables = {}, token = null) {
  const headers = { 'Content-Type': 'application/json' };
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
export async function gqlOk(query, variables = {}, token = null) {
  const r = await gql(query, variables, token);
  if (r.errors.length > 0) fail(`unexpected GraphQL error ${r.code ?? '(no code)'}: ${r.errors[0].message}`);
  return r.data;
}

/** Newest-first search of the Mailpit mailbox of one recipient; retries because mail is sent after commit. */
export async function waitForMailCode(recipient, { timeoutMs = 15000, intervalMs = 250 } = {}) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    const res = await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:${recipient}`)}`);
    if (res.ok) {
      const body = await res.json();
      for (const message of body.messages ?? []) {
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
