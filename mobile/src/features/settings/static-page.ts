export type StaticBlock = { kind: 'heading' | 'paragraph'; text: string };

/**
 * Reads the plain-text body of `staticPage` (D-052): paragraphs are separated by a blank line,
 * and a paragraph that starts with "# " is a heading. There is no other markup. Line breaks
 * inside a paragraph are kept. A heading with text on the following lines yields the heading
 * and then a paragraph.
 */
export function parseStaticPage(body: string): StaticBlock[] {
  const blocks: StaticBlock[] = [];
  for (const chunk of body.replace(/\r\n?/g, '\n').split(/\n[ \t]*\n/)) {
    const text = chunk.trim();
    if (text === '') continue;
    if (text.startsWith('# ')) {
      const [first, ...rest] = text.split('\n');
      const heading = first.slice(2).trim();
      if (heading !== '') blocks.push({ kind: 'heading', text: heading });
      const remainder = rest.join('\n').trim();
      if (remainder !== '') blocks.push({ kind: 'paragraph', text: remainder });
    } else {
      blocks.push({ kind: 'paragraph', text });
    }
  }
  return blocks;
}
