import { act, renderHook } from '@testing-library/react-native';

import { useDebouncedValue } from './use-debounced-value';

afterEach(() => jest.useRealTimers());

describe('useDebouncedValue', () => {
  it('returns the first value at once and follows changes after the pause', async () => {
    jest.useFakeTimers();
    const { result, rerender } = await renderHook(
      ({ value }: { value: string }) => useDebouncedValue(value, 300),
      { initialProps: { value: 'a' } },
    );
    expect(result.current).toBe('a');

    await rerender({ value: 'ab' });
    await act(async () => {
      await jest.advanceTimersByTimeAsync(200);
    });
    expect(result.current).toBe('a');
    // Typing again restarts the pause.
    await rerender({ value: 'abc' });
    await act(async () => {
      await jest.advanceTimersByTimeAsync(200);
    });
    expect(result.current).toBe('a');
    await act(async () => {
      await jest.advanceTimersByTimeAsync(150);
    });
    expect(result.current).toBe('abc');
  });
});
