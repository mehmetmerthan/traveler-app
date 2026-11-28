import fs from 'node:fs';
import path from 'node:path';

const docPath = path.resolve(__dirname, '../../../../docs/architecture/DESIGN_SYSTEM.md');

export function readDesignDoc(): string {
  return fs.readFileSync(docPath, 'utf8');
}

/**
 * Returns the table rows (cells without backticks) under the first heading whose text
 * contains `heading`, up to the next heading. Header and separator rows are skipped: only
 * rows whose first cell is wrapped in backticks are returned.
 */
export function tableRows(heading: string): string[][] {
  const lines = readDesignDoc().split(/\r?\n/);
  const start = lines.findIndex((line) => /^#{2,4} /.test(line) && line.includes(heading));
  if (start === -1) throw new Error(`Heading not found in DESIGN_SYSTEM.md: ${heading}`);
  const rows: string[][] = [];
  for (const line of lines.slice(start + 1)) {
    if (/^#{1,4} /.test(line)) break;
    if (!line.startsWith('|')) continue;
    const cells = line
      .split('|')
      .slice(1, -1)
      .map((cell) => cell.trim());
    if (/^`.+`$/.test(cells[0] ?? '')) rows.push(cells.map((cell) => cell.replace(/`/g, '')));
  }
  return rows;
}
