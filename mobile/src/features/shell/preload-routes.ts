import { readdirSync } from 'node:fs';
import path from 'node:path';

/**
 * Test support for the router suites. Loads every route module of `appRoot` while the suite is
 * being set up, so that the one-time cost of importing the whole app (seconds on a loaded
 * machine) is not charged to the first test, which has the ordinary per-test timeout.
 *
 * Call it after the `jest.mock` calls of the suite. The modules go into the suite's own module
 * registry, so tests see exactly the code they would have loaded lazily.
 */
export function preloadRoutes(appRoot: string): void {
  const visit = (directory: string) => {
    for (const entry of readdirSync(directory, { withFileTypes: true })) {
      const file = path.join(directory, entry.name);
      if (entry.isDirectory()) visit(file);
      // A dynamic require is the point: the files are only known by walking the folder.
      // eslint-disable-next-line @typescript-eslint/no-require-imports
      else if (entry.name.endsWith('.tsx')) require(file);
    }
  };
  visit(appRoot);
}
