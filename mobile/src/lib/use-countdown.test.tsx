import { act, renderHook } from '@testing-library/react-native';

import { useCountdown } from './use-countdown';

afterEach(() => jest.useRealTimers());

describe('useCountdown', () => {
  it('counts whole seconds down to zero and stops', async () => {
    jest.useFakeTimers();
    const { result } = await renderHook(() => useCountdown(3));
    expect(result.current).toBe(3);
    await act(async () => {
      await jest.advanceTimersByTimeAsync(2000);
    });
    expect(result.current).toBe(1);
    await act(async () => {
      await jest.advanceTimersByTimeAsync(5000);
    });
    expect(result.current).toBe(0);
  });

  it('rounds a fractional wait up and treats no wait as zero', async () => {
    const wait = await renderHook(() => useCountdown(2.2));
    expect(wait.result.current).toBe(3);
    const none = await renderHook(() => useCountdown(null));
    expect(none.result.current).toBe(0);
  });

  it('starts again for a new wait', async () => {
    jest.useFakeTimers();
    const { result, rerender } = await renderHook(
      ({ seconds }: { seconds: number }) => useCountdown(seconds),
      { initialProps: { seconds: 2 } },
    );
    await act(async () => {
      await jest.advanceTimersByTimeAsync(2000);
    });
    expect(result.current).toBe(0);
    await rerender({ seconds: 5 });
    expect(result.current).toBe(5);
  });
});
