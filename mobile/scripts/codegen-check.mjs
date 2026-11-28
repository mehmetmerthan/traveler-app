// Regenerates GraphQL code into a temporary folder and fails if it differs from the committed
// files in src/graphql/. Never modifies the working tree.
import { spawnSync } from 'node:child_process';
import { existsSync, mkdtempSync, readdirSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const committed = process.env.CODEGEN_COMMITTED_DIR ?? 'src/graphql';
const out = mkdtempSync(join(tmpdir(), 'gezgin-codegen-'));

function list(dir) {
  return existsSync(dir) ? readdirSync(dir).sort() : [];
}

function read(dir, name) {
  return readFileSync(join(dir, name), 'utf8').replace(/\r\n/g, '\n');
}

let exitCode = 0;
try {
  const run = spawnSync('npx', ['graphql-codegen', '--config', 'codegen.ts'], {
    env: { ...process.env, CODEGEN_OUTPUT_DIR: out.replaceAll('\\', '/') + '/' },
    stdio: ['ignore', 'ignore', 'inherit'],
    shell: true,
  });
  if (run.status !== 0) {
    console.error('codegen:check: code generation failed.');
    exitCode = 1;
  } else {
    const generated = list(out);
    const existing = list(committed);
    const problems = [];
    for (const name of new Set([...generated, ...existing])) {
      if (!generated.includes(name)) problems.push(`stale file: ${name}`);
      else if (!existing.includes(name)) problems.push(`missing file: ${name}`);
      else if (read(out, name) !== read(committed, name)) problems.push(`differs: ${name}`);
    }
    if (problems.length > 0) {
      console.error('codegen:check FAILED. Run `npm run codegen` and commit src/graphql/.');
      for (const problem of problems) console.error(`  - ${problem}`);
      exitCode = 1;
    } else {
      console.log('codegen:check OK: generated code is up to date.');
    }
  }
} finally {
  rmSync(out, { recursive: true, force: true });
}
process.exit(exitCode);
