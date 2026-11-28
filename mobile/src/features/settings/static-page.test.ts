import { parseStaticPage } from './static-page';

describe('parseStaticPage', () => {
  it('splits paragraphs on blank lines and reads "# " headings', () => {
    expect(parseStaticPage('# Title\n\nFirst.\n\nSecond.')).toEqual([
      { kind: 'heading', text: 'Title' },
      { kind: 'paragraph', text: 'First.' },
      { kind: 'paragraph', text: 'Second.' },
    ]);
  });

  it('keeps line breaks inside a paragraph', () => {
    expect(parseStaticPage('Line one\nLine two')).toEqual([
      { kind: 'paragraph', text: 'Line one\nLine two' },
    ]);
  });

  it('accepts Windows line endings and extra blank lines', () => {
    expect(parseStaticPage('# A\r\n\r\n\r\n\r\nB\r\n')).toEqual([
      { kind: 'heading', text: 'A' },
      { kind: 'paragraph', text: 'B' },
    ]);
  });

  it('splits a heading from text that follows it directly', () => {
    expect(parseStaticPage('# Heading\nText right after')).toEqual([
      { kind: 'heading', text: 'Heading' },
      { kind: 'paragraph', text: 'Text right after' },
    ]);
  });

  it('treats a hash without a space as ordinary text', () => {
    expect(parseStaticPage('#nospace')).toEqual([{ kind: 'paragraph', text: '#nospace' }]);
  });

  it('is empty for an empty body', () => {
    expect(parseStaticPage(' \n\n ')).toEqual([]);
  });
});
