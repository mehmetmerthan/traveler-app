import { scrollToRow } from './reveal-comment';

describe('scrollToRow', () => {
  it('measures the row against the scroll content and scrolls to it, leaving a margin', () => {
    const content = { id: 'content' };
    const scroll = { getInnerViewRef: () => content, scrollTo: jest.fn() };
    const row = {
      measureLayout: jest.fn((_to: never, onSuccess: (x: number, y: number) => void) =>
        onSuccess(0, 480),
      ),
    };
    scrollToRow(scroll, row, 32, true);
    expect(row.measureLayout.mock.calls[0][0]).toBe(content);
    expect(scroll.scrollTo).toHaveBeenCalledWith({ y: 448, animated: true });
  });

  it('never scrolls above the top, and does not animate when asked not to', () => {
    const scroll = { getInnerViewRef: () => ({}), scrollTo: jest.fn() };
    const row = { measureLayout: (_to: never, ok: (x: number, y: number) => void) => ok(0, 10) };
    scrollToRow(scroll, row, 32, false);
    expect(scroll.scrollTo).toHaveBeenCalledWith({ y: 0, animated: false });
  });

  it('does nothing without a scroll view or a content view', () => {
    const row = { measureLayout: jest.fn() };
    scrollToRow(null, row, 32, true);
    scrollToRow({ getInnerViewRef: () => null, scrollTo: jest.fn() }, row, 32, true);
    expect(row.measureLayout).not.toHaveBeenCalled();
  });
});
