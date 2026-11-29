import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

/** MAP-8: the map is built from completed check-ins only and never reads the device position. */
describe('visit map sources', () => {
  const files = readdirSync(__dirname).filter(
    (name) => /\.tsx?$/.test(name) && !/\.test\.tsx?$/.test(name) && name !== 'test-utils.ts',
  );

  it.each(files)('%s does not use the location module', (name) => {
    const source = readFileSync(join(__dirname, name), 'utf8');
    expect(source).not.toMatch(/expo-location|@\/lib\/location|showsUserLocation=\{true\}/);
  });
});
