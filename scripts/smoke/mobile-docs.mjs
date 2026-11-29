// The GraphQL documents of the mobile app, read from the generated files (mobile/src/graphql/gql.ts holds every document as text,
// graphql.ts exports one `<Name>Document` per operation). The list is never typed by hand: the journey runs every operation through
// MobileDocuments.run(), and finish() fails when an operation of the generated files was not executed, so a document that a future
// mobile change adds cannot be missed (docs/architecture/TESTING.md section 1.4).
import fs from 'node:fs';
import { fileURLToPath } from 'node:url';
import { assert, fail, gql } from './lib.mjs';

const GENERATED_DIR = fileURLToPath(new URL('../../mobile/src/graphql/', import.meta.url));
const ENTRY = /^\s*("(?:[^"\\]|\\.)*"):\s*typeof types\.(\w+),?$/gm;
const OPERATION = /^\s*(query|mutation|subscription)\s+(\w+)/m;
const FRAGMENT = /^\s*fragment\s+(\w+)\s+on\s+\w+/m;
const SPREAD = /\.\.\.\s*(\w+)/g;

/** Every operation of the mobile app with its complete text (fragments appended): Map(name -> { name, kind, text }). */
export function loadMobileOperations() {
  const gqlSource = fs.readFileSync(`${GENERATED_DIR}gql.ts`, 'utf8');
  const graphqlSource = fs.readFileSync(`${GENERATED_DIR}graphql.ts`, 'utf8');
  const operations = new Map();
  const fragments = new Map();
  for (const match of gqlSource.matchAll(ENTRY)) {
    const text = JSON.parse(match[1]);
    const fragment = FRAGMENT.exec(text);
    if (fragment) {
      fragments.set(fragment[1], text);
      continue;
    }
    const operation = OPERATION.exec(text);
    assert(operation, `a document of gql.ts is neither an operation nor a fragment: ${text.slice(0, 60)}`);
    operations.set(operation[2], { name: operation[2], kind: operation[1], text });
  }
  // The exports of graphql.ts are the second witness: one Document per operation, one FragmentDoc per fragment.
  const exported = [...graphqlSource.matchAll(/^export const (\w+)Document = /gm)].map((m) => m[1]);
  const exportedFragments = [...graphqlSource.matchAll(/^export const (\w+)FragmentDoc = /gm)].map((m) => m[1]);
  assert(exported.length === operations.size, `graphql.ts exports ${exported.length} operations, gql.ts has ${operations.size}`);
  assert(exportedFragments.length === fragments.size, `graphql.ts exports ${exportedFragments.length} fragments, gql.ts has ${fragments.size}`);
  for (const name of exported) assert(operations.has(name), `the exported document ${name}Document has no text in gql.ts`);
  for (const [name, op] of operations) op.text = withFragments(op.text, fragments, name);
  return operations;
}

/** The operation text followed by every fragment it uses, directly or through other fragments. */
function withFragments(text, fragments, owner) {
  const needed = new Set();
  const queue = [text];
  while (queue.length > 0) {
    for (const spread of queue.shift().matchAll(SPREAD)) {
      const name = spread[1];
      if (needed.has(name)) continue;
      const fragment = fragments.get(name);
      if (!fragment) fail(`${owner} uses the fragment ${name}, which gql.ts does not define`);
      needed.add(name);
      queue.push(fragment);
    }
  }
  return [text, ...[...needed].map((n) => fragments.get(n))].join('\n');
}

export class MobileDocuments {
  constructor() {
    this.operations = loadMobileOperations();
    this.executed = new Map();
  }

  get total() {
    return this.operations.size;
  }

  /** Executes one operation exactly as the app would, with real variables; any GraphQL error fails the step. Returns data. */
  async run(name, variables = {}, token = null, headers = {}) {
    const op = this.operations.get(name);
    if (!op) fail(`${name} is not an operation of the mobile app (mobile/src/graphql)`);
    const r = await gql(op.text, variables, token, headers);
    if (r.errors.length > 0) {
      fail(`the mobile document ${name} failed: ${r.code ?? '(no code)'}: ${r.errors[0].message} ${JSON.stringify(r.errors[0].extensions ?? {}).slice(0, 300)}`);
    }
    assert(r.data !== null, `the mobile document ${name} returned no data`);
    this.executed.set(name, (this.executed.get(name) ?? 0) + 1);
    return r.data;
  }

  /** The operations of the generated files that no step executed. */
  missing() {
    return [...this.operations.keys()].filter((n) => !this.executed.has(n));
  }

  /** Fails unless every operation was executed; returns the counts for the report line. */
  finish() {
    const missing = this.missing();
    if (missing.length > 0) fail(`mobile documents that no step executed (${missing.length} of ${this.total}): ${missing.join(', ')}`);
    return { executed: this.executed.size, total: this.total };
  }
}
