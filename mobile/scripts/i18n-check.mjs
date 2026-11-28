// Fails if the locale files do not have identical key sets (nested keys included).
import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

const dir = process.env.I18N_DIR ?? 'src/locales';

function flatten(value, prefix = '') {
  return Object.entries(value).flatMap(([key, child]) => {
    const path = prefix ? `${prefix}.${key}` : key;
    return child !== null && typeof child === 'object' ? flatten(child, path) : [path];
  });
}

const files = readdirSync(dir).filter((file) => file.endsWith('.json'));
const keys = Object.fromEntries(
  files.map((file) => [file, new Set(flatten(JSON.parse(readFileSync(join(dir, file), 'utf8'))))]),
);
const all = new Set(Object.values(keys).flatMap((set) => [...set]));

let failed = false;
for (const [file, set] of Object.entries(keys)) {
  const missing = [...all].filter((key) => !set.has(key));
  if (missing.length > 0) {
    failed = true;
    console.error(`${file} is missing: ${missing.join(', ')}`);
  }
}
if (failed) {
  console.error('i18n:check FAILED.');
  process.exit(1);
}
console.log(`i18n:check OK: ${files.length} locale files, ${all.size} keys each.`);
