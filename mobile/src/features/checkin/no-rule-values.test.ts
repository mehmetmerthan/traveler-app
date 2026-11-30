import { readdirSync, readFileSync, statSync } from 'node:fs';
import path from 'node:path';

/**
 * The server owns every rule value (BR-2): check-in radius, accuracy limit, photo count, caption
 * length, comment length, upload size and points all reach the app as API data. This guard fails when product
 * code in the check-in flow binds a number to a name that looks like one of them. Timeouts and
 * debounce delays are technical settings and are named as such (`...Ms`).
 */
const roots = [
  'features/checkin',
  'features/challenges',
  'features/leaderboard',
  'features/places',
  'features/feed',
  'features/social',
  'features/badges',
  'features/statistics',
  'features/profile',
  'features/notifications',
  'lib/location',
  'lib/media',
].map((folder) => path.resolve(__dirname, '../../', folder));
const ruleLike =
  /\b\w*(radius|accuracy|maxPhotos|photoLimit|captionMax|captionLength|maxUpload|maxBytes|points|allowed|distanceLimit)\w*\s*[:=]\s*-?\d/i;

function sourceFiles(folder: string): string[] {
  return readdirSync(folder).flatMap((name) => {
    const full = path.join(folder, name);
    if (statSync(full).isDirectory()) return sourceFiles(full);
    return /\.(ts|tsx)$/.test(name) && !/\.test\.|test-utils/.test(name) ? [full] : [];
  });
}

describe('no rule values in the app', () => {
  const files = roots.flatMap(sourceFiles);

  it('looks at the check-in, places, feed, social, badges, statistics, profile, notifications, location and media code', () => {
    expect(files.length).toBeGreaterThan(15);
  });

  it.each(files.map((file) => [path.relative(path.resolve(__dirname, '../../'), file), file]))(
    '%s binds no number to a rule-like name',
    (_name, file) => {
      const offending = readFileSync(file, 'utf8')
        .split('\n')
        .filter((line) => !line.trim().startsWith('*') && !line.trim().startsWith('//'))
        .filter((line) => ruleLike.test(line));
      expect(offending).toEqual([]);
    },
  );
});
