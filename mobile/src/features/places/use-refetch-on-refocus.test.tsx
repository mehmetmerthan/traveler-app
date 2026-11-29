import { renderHook } from '@testing-library/react-native';
import { useFocusEffect } from 'expo-router';

import { useRefetchOnRefocus } from './use-refetch-on-refocus';

jest.mock('expo-router', () => ({ useFocusEffect: jest.fn() }));

/** The effect `useFocusEffect` was given, so the test can focus and blur it by hand. */
function captureEffect() {
  const mocked = jest.mocked(useFocusEffect);
  const effect = mocked.mock.calls[mocked.mock.calls.length - 1][0];
  return effect;
}

describe('useRefetchOnRefocus', () => {
  it('does nothing on the first focus and refetches when focus returns', async () => {
    const refetch = jest.fn();
    await renderHook(() => useRefetchOnRefocus(refetch));
    const effect = captureEffect();

    const blur = effect();
    expect(refetch).not.toHaveBeenCalled();

    (blur as () => void)();
    effect();
    expect(refetch).toHaveBeenCalledTimes(1);

    // Focusing again without a blur in between asks for nothing more.
    effect();
    expect(refetch).toHaveBeenCalledTimes(1);
  });

  it('calls the latest refetch function', async () => {
    const first = jest.fn();
    const second = jest.fn();
    const view = await renderHook(({ fn }: { fn: () => void }) => useRefetchOnRefocus(fn), {
      initialProps: { fn: first as () => void },
    });
    const effect = captureEffect();
    const blur = effect() as () => void;
    await view.rerender({ fn: second });
    blur();
    effect();
    expect(first).not.toHaveBeenCalled();
    expect(second).toHaveBeenCalledTimes(1);
  });
});
