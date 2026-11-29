import { act, fireEvent, screen } from '@testing-library/react-native';
import { AccessibilityInfo, Text as NativeText } from 'react-native';

import { successHaptic } from '@/lib/haptics';

import { CelebrationProvider, useCelebration, type CelebrationOptions } from './celebration';
import { createRandom, generateConfetti } from './confetti';
import { renderUi } from './test-utils';
import { ToastProvider, useToast } from './toast';
import { celebration } from '../theme/motion';

// The 60-piece confetti burst is CPU-heavy under fake timers. Tests that are not about the burst
// render a stand-in; the test that asserts the burst turns the real component back on.
let mockRealConfetti = false;
jest.mock('./confetti', () => {
  const actual = jest.requireActual('./confetti');
  return {
    ...actual,
    Confetti: (props: unknown) => (mockRealConfetti ? actual.Confetti(props) : null),
  };
});

jest.mock('@/lib/haptics', () => ({ successHaptic: jest.fn(() => Promise.resolve()) }));

function mockReduceMotion(enabled: boolean) {
  jest.spyOn(AccessibilityInfo, 'isReduceMotionEnabled').mockResolvedValue(enabled);
}

function Trigger({ options, label = 'go' }: { options: CelebrationOptions; label?: string }) {
  const { show } = useCelebration();
  return (
    <NativeText testID={label} onPress={() => show(options)}>
      {label}
    </NativeText>
  );
}

async function renderCelebration(ui: React.ReactElement) {
  const view = await renderUi(
    <ToastProvider>
      <CelebrationProvider>{ui}</CelebrationProvider>
    </ToastProvider>,
  );
  await act(async () => undefined); // let the reduce-motion setting resolve
  return view;
}

/** The dismiss action becomes tappable at the `settle` step of the choreography. */
async function playUntilSettled() {
  await act(async () => {
    jest.advanceTimersByTime(celebration.steps[4].delay + 50);
  });
}

afterEach(() => {
  mockRealConfetti = false;
  jest.restoreAllMocks();
  jest.useRealTimers();
  (successHaptic as jest.Mock).mockClear();
});

describe('Celebration', () => {
  it('shows title, subtitle, value and the art slot, then dismisses', async () => {
    mockReduceMotion(false);
    jest.useFakeTimers();
    const onDismiss = jest.fn();
    await renderCelebration(
      <Trigger
        options={{
          title: 'Badge earned',
          subtitle: 'Istanbul Explorer',
          value: '+120',
          art: <NativeText>emblem</NativeText>,
          onDismiss,
        }}
      />,
    );
    expect(screen.queryByTestId('celebration')).toBeNull();

    await fireEvent.press(screen.getByTestId('go'));
    expect(screen.getByText('Badge earned')).toBeTruthy();
    expect(screen.getByText('Istanbul Explorer')).toBeTruthy();
    expect(screen.getByText('+120')).toBeTruthy();
    expect(screen.getByText('emblem')).toBeTruthy();

    // Not tappable while the celebration is still playing.
    await fireEvent.press(screen.getByTestId('celebration-dismiss'));
    expect(screen.getByTestId('celebration')).toBeTruthy();

    await playUntilSettled();
    await fireEvent.press(screen.getByRole('button', { name: 'Continue' }));
    expect(screen.queryByTestId('celebration')).toBeNull();
    expect(onDismiss).toHaveBeenCalledTimes(1);
  });

  it('plays queued celebrations one after another in order', async () => {
    mockReduceMotion(false);
    jest.useFakeTimers();
    const order: string[] = [];
    function Many() {
      const { show } = useCelebration();
      return (
        <NativeText
          testID="many"
          onPress={() => {
            show({ title: 'First', onDismiss: () => order.push('first') });
            show({ title: 'Second', onDismiss: () => order.push('second') });
            show({ title: 'Third', onDismiss: () => order.push('third') });
          }}
        >
          many
        </NativeText>
      );
    }
    await renderCelebration(<Many />);
    await fireEvent.press(screen.getByTestId('many'));

    expect(screen.getByText('First')).toBeTruthy();
    expect(screen.queryByText('Second')).toBeNull();
    await playUntilSettled();
    await fireEvent.press(screen.getByTestId('celebration-dismiss'));
    expect(screen.getByText('Second')).toBeTruthy();
    expect(screen.queryByText('First')).toBeNull();
    await playUntilSettled();
    await fireEvent.press(screen.getByTestId('celebration-dismiss'));
    expect(screen.getByText('Third')).toBeTruthy();
    await playUntilSettled();
    await fireEvent.press(screen.getByTestId('celebration-dismiss'));
    expect(screen.queryByTestId('celebration')).toBeNull();
    expect(order).toEqual(['first', 'second', 'third']);
  });

  it('dismiss() from the hook closes the current one', async () => {
    mockReduceMotion(false);
    function Controls() {
      const { show, dismiss } = useCelebration();
      return (
        <>
          <NativeText testID="open" onPress={() => show({ title: 'Hello' })}>
            open
          </NativeText>
          <NativeText testID="close" onPress={dismiss}>
            close
          </NativeText>
        </>
      );
    }
    await renderCelebration(<Controls />);
    await fireEvent.press(screen.getByTestId('open'));
    expect(screen.getByText('Hello')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('close'));
    expect(screen.queryByText('Hello')).toBeNull();
  });

  it('draws the confetti burst with the design-token count when motion is allowed', async () => {
    mockReduceMotion(false);
    mockRealConfetti = true;
    await renderCelebration(<Trigger options={{ title: 'Yay' }} />);
    await fireEvent.press(screen.getByTestId('go'));
    const confetti = screen.getByTestId('celebration-confetti', { includeHiddenElements: true });
    expect(confetti.children).toHaveLength(celebration.confettiCount);
  });

  it('fires one success haptic at the emblem step', async () => {
    mockReduceMotion(false);
    jest.useFakeTimers();
    await renderCelebration(<Trigger options={{ title: 'Yay' }} />);
    await fireEvent.press(screen.getByTestId('go'));
    expect(successHaptic).not.toHaveBeenCalled();
    await act(async () => {
      jest.advanceTimersByTime(celebration.steps[1].delay + 1);
    });
    expect(successHaptic).toHaveBeenCalledTimes(1);
  });

  it('with reduce motion on: no confetti, content at once, haptic still fires', async () => {
    mockReduceMotion(true);
    await renderCelebration(
      <Trigger options={{ title: 'Calm', art: <NativeText>emblem</NativeText> }} />,
    );
    await fireEvent.press(screen.getByTestId('go'));
    await act(async () => undefined);

    expect(
      screen.queryByTestId('celebration-confetti', { includeHiddenElements: true }),
    ).toBeNull();
    expect(screen.getByText('Calm')).toBeTruthy();
    expect(screen.getByText('emblem')).toBeTruthy();
    // The dismiss action is usable immediately: nothing waits for an animation.
    await fireEvent.press(screen.getByRole('button', { name: 'Continue' }));
    expect(screen.queryByTestId('celebration')).toBeNull();
    expect(successHaptic).toHaveBeenCalledTimes(1);
  });

  it('shows the step, the detail line and a skip-all control, and skip-all closes the whole queue', async () => {
    mockReduceMotion(true);
    const order: string[] = [];
    function Sequence() {
      const { show } = useCelebration();
      return (
        <NativeText
          testID="seq"
          onPress={() => {
            show({
              title: 'One',
              detail: 'What it is',
              step: '1 of 2',
              skipAllLabel: 'Skip all',
              onDismiss: () => order.push('one'),
            });
            show({ title: 'Two', onDismiss: () => order.push('two') });
          }}
        >
          seq
        </NativeText>
      );
    }
    await renderCelebration(<Sequence />);
    await fireEvent.press(screen.getByTestId('seq'));
    await act(async () => undefined);
    expect(screen.getByText('What it is')).toBeTruthy();
    expect(screen.getByTestId('celebration-step')).toHaveTextContent('1 of 2');
    await fireEvent.press(screen.getByRole('button', { name: 'Skip all' }));
    expect(screen.queryByTestId('celebration')).toBeNull();
    expect(order).toEqual(['one', 'two']);
  });

  it('dismisses with a tap on the scrim only after the title has appeared', async () => {
    mockReduceMotion(false);
    jest.useFakeTimers();
    await renderCelebration(<Trigger options={{ title: 'Tap me away' }} />);
    await fireEvent.press(screen.getByTestId('go'));
    await fireEvent.press(screen.getByTestId('celebration-scrim'));
    expect(screen.getByTestId('celebration')).toBeTruthy();
    await act(async () => {
      jest.advanceTimersByTime(celebration.steps[3].delay + 10);
    });
    await fireEvent.press(screen.getByTestId('celebration-scrim'));
    expect(screen.queryByTestId('celebration')).toBeNull();
  });

  it('keeps the toast visible above the celebration', async () => {
    mockReduceMotion(false);
    function Both() {
      const { show } = useCelebration();
      const toast = useToast();
      return (
        <NativeText
          testID="both"
          onPress={() => {
            show({ title: 'Yay' });
            toast.show({ message: 'Saved', durationMs: 60000 });
          }}
        >
          both
        </NativeText>
      );
    }
    await renderCelebration(<Both />);
    await fireEvent.press(screen.getByTestId('both'));
    expect(screen.getAllByTestId('toast', { includeHiddenElements: true })).toHaveLength(1);
  });

  it('throws a clear error without a provider', async () => {
    jest.spyOn(console, 'error').mockImplementation(() => undefined);
    await expect(renderUi(<Trigger options={{ title: 'x' }} />)).rejects.toThrow(
      /CelebrationProvider/,
    );
  });
});

describe('confetti generation', () => {
  it('is deterministic for a seed and produces the requested count', () => {
    const a = generateConfetti(60, 4, 7);
    const b = generateConfetti(60, 4, 7);
    expect(a).toHaveLength(60);
    expect(a).toEqual(b);
    expect(generateConfetti(60, 4, 8)).not.toEqual(a);
  });

  it('launches every piece upward and uses only the given colors', () => {
    const pieces = generateConfetti(200, 4, 1);
    expect(pieces.every((p) => p.vy < 0)).toBe(true);
    expect(pieces.every((p) => p.colorIndex >= 0 && p.colorIndex < 4)).toBe(true);
  });

  it('createRandom stays within [0, 1)', () => {
    const random = createRandom(3);
    for (let i = 0; i < 100; i += 1) {
      const value = random();
      expect(value).toBeGreaterThanOrEqual(0);
      expect(value).toBeLessThan(1);
    }
  });
});
