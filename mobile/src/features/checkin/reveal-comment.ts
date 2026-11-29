/** What the reveal needs from the screen's scroll view. */
export type ScrollTarget = {
  getInnerViewRef: () => unknown;
  scrollTo: (options: { y: number; animated: boolean }) => void;
};

/** What it needs from the row to bring into view. */
export type RevealRow = {
  measureLayout: (
    relativeTo: never,
    onSuccess: (x: number, y: number) => void,
    onFail?: () => void,
  ) => void;
};

/**
 * Scrolls `scroll` so that `row` sits `margin` points below the top. The row's position is
 * measured against the scroll view's content, so it is right however deep the row is nested.
 * Does nothing when the scroll view is not there yet or the measurement fails.
 */
export function scrollToRow(
  scroll: ScrollTarget | null | undefined,
  row: RevealRow,
  margin: number,
  animated: boolean,
): void {
  const content = scroll?.getInnerViewRef();
  if (!scroll || !content) return;
  row.measureLayout(
    content as never,
    (_x, y) => scroll.scrollTo({ y: Math.max(0, y - margin), animated }),
    () => undefined,
  );
}
