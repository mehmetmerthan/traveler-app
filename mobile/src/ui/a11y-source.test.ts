import { readdirSync, readFileSync } from 'node:fs';
import path from 'node:path';

/**
 * Source-level accessibility guard (DESIGN_SYSTEM section 10.15). A scan of every non-test
 * `.tsx` file (development screens excluded) that proves three things about how pressables are
 * written: each declares a role, each has an accessible name (an `accessibilityLabel`, or text
 * inside it), and each `IconButton` has a `label`. It reads source text only: what a screen
 * actually renders is covered by the route-map audit and the screens' own tests.
 */
const roots = [path.resolve(__dirname, '..'), path.resolve(__dirname, '../../app')];

function sourceFiles(directory: string): string[] {
  return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const file = path.join(directory, entry.name);
    if (entry.isDirectory()) return entry.name === 'graphql' ? [] : sourceFiles(file);
    const isSource = /\.tsx$/.test(entry.name) && !/\.test\./.test(entry.name);
    return isSource && !file.includes(`${path.sep}dev${path.sep}`) ? [file] : [];
  });
}

/** One opening tag: its props text, the line it starts on and the markup up to its closing tag. */
type Opening = { props: string; line: number; body: string };

function openings(source: string, tag: string): Opening[] {
  const found: Opening[] = [];
  const pattern = new RegExp(String.raw`<${tag}\b([\s\S]*?)>(?=\s*[\n<{(])`, 'g');
  let match: RegExpExecArray | null;
  while ((match = pattern.exec(source))) {
    const end = pattern.lastIndex;
    const close = source.indexOf(`</${tag}>`, end);
    found.push({
      props: match[1],
      line: source.slice(0, match.index).split('\n').length,
      body: match[1].trimEnd().endsWith('/') || close < 0 ? '' : source.slice(end, close),
    });
  }
  return found;
}

/**
 * The only file whose pressable forwards unknown props (`{...rest}`), and so may leave the role
 * and label to its callers: the shared `Touchable` itself. Every other pressable must say both.
 */
const forwardsProps = ['ui/components/touchable.tsx'];

/** Children that give a pressable its accessible name by themselves: text, or a labeled control. */
const namedByChildren = /<Text\b|<Button\b|<Tag\b|<Caption\b|<Chip\b|\{t\(/;

const files = roots.flatMap(sourceFiles);
const forwards = (file: string) =>
  forwardsProps.some((name) => file.split(path.sep).join('/').endsWith(name));

describe('accessibility in source', () => {
  it('finds the source files', () => {
    expect(files.length).toBeGreaterThan(100);
  });

  it('gives every Touchable and Pressable a role (or hides a scrim from assistive technology)', () => {
    const problems: string[] = [];
    let checked = 0;
    for (const file of files) {
      const source = readFileSync(file, 'utf8');
      for (const tag of ['Touchable', 'Pressable']) {
        for (const { props, line } of openings(source, tag)) {
          checked += 1;
          const hasRole = /accessibilityRole|\brole=/.test(props) || forwards(file);
          const hidden = /accessible=\{false\}/.test(props);
          if (!hasRole && !hidden)
            problems.push(`${path.relative(roots[0], file)}:${line} <${tag}>`);
        }
      }
    }
    expect(checked).toBeGreaterThan(30);
    expect(problems).toEqual([]);
  });

  it('gives every Touchable and Pressable a name: a label, or text inside it', () => {
    const problems: string[] = [];
    for (const file of files) {
      const source = readFileSync(file, 'utf8');
      for (const tag of ['Touchable', 'Pressable']) {
        for (const { props, line, body } of openings(source, tag)) {
          const named = /accessibilityLabel|aria-label/.test(props) || namedByChildren.test(body);
          const hidden = /accessible=\{false\}/.test(props);
          if (!named && !hidden && !forwards(file)) {
            problems.push(`${path.relative(roots[0], file)}:${line} <${tag}>`);
          }
        }
      }
    }
    expect(problems).toEqual([]);
  });

  it('rejects a pressable with neither label nor text (the check can fail)', () => {
    const source = `<Touchable accessibilityRole="button" onPress={go}>\n  <Icon name="close" />\n</Touchable>`;
    const [only] = openings(source, 'Touchable');
    expect(/accessibilityLabel/.test(only.props) || namedByChildren.test(only.body)).toBe(false);
  });

  it('gives every IconButton a label', () => {
    const problems: string[] = [];
    let checked = 0;
    for (const file of files) {
      const source = readFileSync(file, 'utf8');
      for (const { props, line } of openings(source, 'IconButton')) {
        checked += 1;
        if (!/\blabel=/.test(props)) problems.push(`${path.relative(roots[0], file)}:${line}`);
      }
    }
    expect(checked).toBeGreaterThan(10);
    expect(problems).toEqual([]);
  });
});
