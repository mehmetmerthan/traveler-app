import { act, fireEvent, screen } from '@testing-library/react-native';
import {
  AccessibilityInfo,
  Animated,
  ScrollView,
  StyleSheet,
  Text as NativeText,
} from 'react-native';

import { colors } from '../theme';
import { ActionSheet } from './action-sheet';
import { BottomSheet, shouldDismissSheet } from './bottom-sheet';
import { Dialog } from './dialog';
import { EmptyState } from './empty-state';
import { ErrorState } from './error-state';
import { OfflineBanner } from './offline-banner';
import { refreshColors, ThemedRefreshControl } from './refresh-control';
import { Skeleton, SkeletonGroup } from './skeleton';
import { renderUi } from './test-utils';
import { ToastProvider, useToast, type ToastOptions } from './toast';

function style(testID: string) {
  return StyleSheet.flatten(
    screen.getByTestId(testID, { includeHiddenElements: true }).props.style,
  );
}

afterEach(() => {
  jest.restoreAllMocks();
  jest.useRealTimers();
});

describe('Skeleton', () => {
  it('uses the sunken color and shape defaults', async () => {
    await renderUi(
      <>
        <Skeleton testID="line" />
        <Skeleton shape="circle" testID="circle" />
        <Skeleton shape="block" height={120} testID="block" />
      </>,
    );
    expect(style('line').backgroundColor).toBe(colors.sunken);
    expect(style('circle').width).toBe(style('circle').height);
    expect(style('block').height).toBe(120);
  });

  function fakeLoop() {
    const start = jest.fn();
    const stop = jest.fn();
    jest
      .spyOn(Animated, 'loop')
      .mockReturnValue({ start, stop, reset: jest.fn() } as unknown as Animated.CompositeAnimation);
    return { start, stop };
  }

  it('pulses by default and stops on unmount', async () => {
    const { start, stop } = fakeLoop();
    const { unmount } = await renderUi(<Skeleton />);
    expect(start).toHaveBeenCalledTimes(1);
    expect(stop).not.toHaveBeenCalled();
    await unmount();
    expect(stop).toHaveBeenCalledTimes(1);
  });

  it('stops pulsing and stays opaque when reduce motion is on', async () => {
    jest.spyOn(AccessibilityInfo, 'isReduceMotionEnabled').mockResolvedValue(true);
    const { start, stop } = fakeLoop();
    await renderUi(<Skeleton testID="s" />);
    await act(async () => {});
    // Whatever started before the setting resolved has been stopped, and nothing new started.
    expect(stop).toHaveBeenCalledTimes(start.mock.calls.length);
    expect(style('s').opacity).toBe(1);
  });

  it('a group announces one busy "Loading"', async () => {
    await renderUi(
      <SkeletonGroup>
        <Skeleton />
        <Skeleton />
      </SkeletonGroup>,
    );
    const group = screen.getByRole('progressbar', { name: 'Loading' });
    expect(group).toBeBusy();
  });
});

describe('EmptyState', () => {
  it('shows the given content and runs the action', async () => {
    const onPress = jest.fn();
    await renderUi(
      <EmptyState
        title="No check-ins yet"
        body="Visit a place and check in."
        action={{ label: 'Find places', onPress }}
      />,
    );
    expect(screen.getByRole('header', { name: 'No check-ins yet' })).toBeTruthy();
    expect(screen.getByText('Visit a place and check in.')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Find places' }));
    expect(onPress).toHaveBeenCalled();
  });

  it('falls back to localized defaults and has no action by default', async () => {
    await renderUi(<EmptyState />);
    expect(screen.getByText('Nothing here yet')).toBeTruthy();
    expect(screen.queryByRole('button')).toBeNull();
  });
});

describe('ErrorState', () => {
  it('shows the localized default and retries', async () => {
    const onRetry = jest.fn();
    await renderUi(<ErrorState onRetry={onRetry} />);
    expect(screen.getByText('Something went wrong')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    expect(onRetry).toHaveBeenCalledTimes(1);
  });

  it('shows a busy retry button while retrying and ignores presses', async () => {
    const onRetry = jest.fn();
    await renderUi(<ErrorState onRetry={onRetry} retrying />);
    const retry = screen.getByRole('button', { name: 'Try again' });
    expect(retry).toBeBusy();
    await fireEvent.press(retry);
    expect(onRetry).not.toHaveBeenCalled();
  });

  it('has an offline variant and a custom message', async () => {
    await renderUi(<ErrorState offline message="Custom" />);
    expect(screen.getByText('You are offline')).toBeTruthy();
    expect(screen.getByText('Custom')).toBeTruthy();
  });

  it('omits the retry button when there is nothing to retry', async () => {
    await renderUi(<ErrorState />);
    expect(screen.queryByRole('button')).toBeNull();
  });
});

describe('OfflineBanner', () => {
  it('renders nothing while online', async () => {
    await renderUi(<OfflineBanner visible={false} testID="banner" />);
    expect(screen.queryByTestId('banner')).toBeNull();
  });

  it('announces itself as an alert while offline', async () => {
    await renderUi(<OfflineBanner visible testID="banner" />);
    expect(screen.getByRole('alert')).toBeTruthy();
    expect(screen.getByText('You are offline')).toBeTruthy();
    expect(style('banner').backgroundColor).toBe(colors.warningSoft);
  });
});

function ToastTrigger({ options }: { options: ToastOptions }) {
  const toast = useToast();
  return (
    <NativeText onPress={() => toast.show(options)} testID="trigger">
      show
    </NativeText>
  );
}

describe('Toast', () => {
  it('shows a message, announces it and auto-dismisses', async () => {
    jest.useFakeTimers();
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibility');
    await renderUi(
      <ToastProvider>
        <ToastTrigger options={{ message: 'Check-in saved', tone: 'success', durationMs: 3000 }} />
      </ToastProvider>,
    );
    expect(screen.queryByText('Check-in saved')).toBeNull();

    await fireEvent.press(screen.getByTestId('trigger'));
    expect(screen.getByText('Check-in saved')).toBeTruthy();
    expect(announce).toHaveBeenCalledWith('Check-in saved');

    await act(async () => {
      jest.advanceTimersByTime(2999);
    });
    expect(screen.getByText('Check-in saved')).toBeTruthy();
    await act(async () => {
      jest.advanceTimersByTime(2);
    });
    expect(screen.queryByText('Check-in saved')).toBeNull();
  });

  it('a new toast replaces the current one and restarts the timer', async () => {
    jest.useFakeTimers();
    function Two() {
      const toast = useToast();
      return (
        <>
          <NativeText onPress={() => toast.show({ message: 'First' })} testID="one">
            one
          </NativeText>
          <NativeText onPress={() => toast.show({ message: 'Second' })} testID="two">
            two
          </NativeText>
        </>
      );
    }
    await renderUi(
      <ToastProvider>
        <Two />
      </ToastProvider>,
    );
    await fireEvent.press(screen.getByTestId('one'));
    await act(async () => {
      jest.advanceTimersByTime(3000);
    });
    await fireEvent.press(screen.getByTestId('two'));
    expect(screen.queryByText('First')).toBeNull();
    await act(async () => {
      jest.advanceTimersByTime(3000);
    });
    expect(screen.getByText('Second')).toBeTruthy();
    await act(async () => {
      jest.advanceTimersByTime(2000);
    });
    expect(screen.queryByText('Second')).toBeNull();
  });

  it('can be dismissed by the user', async () => {
    jest.useFakeTimers();
    await renderUi(
      <ToastProvider>
        <ToastTrigger options={{ message: 'Saved' }} />
      </ToastProvider>,
    );
    await fireEvent.press(screen.getByTestId('trigger'));
    await fireEvent.press(screen.getByRole('button', { name: 'Dismiss' }));
    expect(screen.queryByText('Saved')).toBeNull();
  });

  it('runs the action and closes', async () => {
    jest.useFakeTimers();
    const onAction = jest.fn();
    await renderUi(
      <ToastProvider>
        <ToastTrigger options={{ message: 'Removed', actionLabel: 'Undo', onAction }} />
      </ToastProvider>,
    );
    await fireEvent.press(screen.getByTestId('trigger'));
    await fireEvent.press(screen.getByRole('button', { name: 'Undo' }));
    expect(onAction).toHaveBeenCalled();
    expect(screen.queryByText('Removed')).toBeNull();
  });

  it('uses the status color for the tone', async () => {
    jest.useFakeTimers();
    await renderUi(
      <ToastProvider>
        <ToastTrigger options={{ message: 'Failed', tone: 'error' }} />
      </ToastProvider>,
    );
    await fireEvent.press(screen.getByTestId('trigger'));
    expect(style('toast').backgroundColor).toBe(colors.danger);
  });

  it('useToast outside a provider fails loudly', async () => {
    jest.spyOn(console, 'error').mockImplementation(() => undefined);
    await expect(renderUi(<ToastTrigger options={{ message: 'x' }} />)).rejects.toThrow(
      'useToast must be used inside a ToastProvider',
    );
  });
});

describe('Dialog', () => {
  it('shows title and message and calls confirm and cancel', async () => {
    const onConfirm = jest.fn();
    const onCancel = jest.fn();
    await renderUi(
      <Dialog
        visible
        title="Sign out?"
        message="You can sign in again."
        onConfirm={onConfirm}
        onCancel={onCancel}
      />,
    );
    expect(screen.getByRole('header', { name: 'Sign out?' })).toBeTruthy();
    expect(screen.getByText('You can sign in again.')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Confirm' }));
    expect(onConfirm).toHaveBeenCalledTimes(1);
    await fireEvent.press(screen.getByRole('button', { name: 'Cancel' }));
    expect(onCancel).toHaveBeenCalledTimes(1);
  });

  it('destructive uses the danger button and custom labels', async () => {
    await renderUi(
      <Dialog
        visible
        destructive
        title="Delete?"
        confirmLabel="Delete"
        cancelLabel="Keep"
        onConfirm={jest.fn()}
        onCancel={jest.fn()}
      />,
    );
    const confirm = screen.getByRole('button', { name: 'Delete' });
    expect(StyleSheet.flatten(confirm.props.style).backgroundColor).toBe(colors.danger);
    expect(screen.getByRole('button', { name: 'Keep' })).toBeTruthy();
  });

  it('loading shows busy, blocks both buttons', async () => {
    const onConfirm = jest.fn();
    const onCancel = jest.fn();
    await renderUi(
      <Dialog visible loading title="Deleting" onConfirm={onConfirm} onCancel={onCancel} />,
    );
    expect(screen.getByRole('button', { name: 'Confirm' })).toBeBusy();
    await fireEvent.press(screen.getByRole('button', { name: 'Confirm' }));
    await fireEvent.press(screen.getByRole('button', { name: 'Cancel' }));
    expect(onConfirm).not.toHaveBeenCalled();
    expect(onCancel).not.toHaveBeenCalled();
  });

  it('can hide the cancel button and renders nothing when not visible', async () => {
    const { rerender } = await renderUi(
      <Dialog visible hideCancel title="Done" onConfirm={jest.fn()} onCancel={jest.fn()} />,
    );
    expect(screen.queryByRole('button', { name: 'Cancel' })).toBeNull();
    await rerender(
      <Dialog visible={false} title="Done" onConfirm={jest.fn()} onCancel={jest.fn()} />,
    );
    expect(screen.queryByText('Done')).toBeNull();
  });
});

describe('BottomSheet', () => {
  it('shows title and content when visible and nothing when not', async () => {
    const { rerender } = await renderUi(
      <BottomSheet visible={false} onClose={jest.fn()} title="Filters">
        <NativeText>Body</NativeText>
      </BottomSheet>,
    );
    expect(screen.queryByText('Body')).toBeNull();
    await rerender(
      <BottomSheet visible onClose={jest.fn()} title="Filters">
        <NativeText>Body</NativeText>
      </BottomSheet>,
    );
    expect(screen.getByRole('header', { name: 'Filters' })).toBeTruthy();
    expect(screen.getByText('Body')).toBeTruthy();
  });

  it('closes from the scrim', async () => {
    const onClose = jest.fn();
    await renderUi(
      <BottomSheet visible onClose={onClose}>
        <NativeText>Body</NativeText>
      </BottomSheet>,
    );
    await fireEvent.press(
      screen.getByRole('button', { name: 'Close sheet', includeHiddenElements: true }),
    );
    expect(onClose).toHaveBeenCalled();
  });

  /** A responder event for one finger that started at y = 0 and is now at `y`. */
  const touch = (y: number, timestamp: number) => ({
    nativeEvent: { touches: [{ pageX: 0, pageY: y }] },
    touchHistory: {
      indexOfSingleActiveTouch: 0,
      mostRecentTimeStamp: timestamp,
      numberActiveTouches: 1,
      touchBank: [
        {
          touchActive: true,
          startPageX: 0,
          startPageY: 0,
          startTimeStamp: 0,
          currentPageX: 0,
          currentPageY: y,
          currentTimeStamp: timestamp,
          previousPageX: 0,
          previousPageY: 0,
          previousTimeStamp: 0,
        },
      ],
    },
  });

  it('closes when the grab handle is dragged far enough down', async () => {
    const onClose = jest.fn();
    await renderUi(
      <BottomSheet visible onClose={onClose} testID="sheet">
        <NativeText>Body</NativeText>
      </BottomSheet>,
    );
    const handle = screen.getByTestId('sheet-handle', { includeHiddenElements: true });
    await fireEvent(handle, 'responderGrant', touch(0, 0));
    await fireEvent(handle, 'responderMove', touch(200, 300));
    await fireEvent(handle, 'responderRelease', touch(200, 300));
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('stays open when the grab handle is only nudged', async () => {
    const onClose = jest.fn();
    await renderUi(
      <BottomSheet visible onClose={onClose} testID="sheet">
        <NativeText>Body</NativeText>
      </BottomSheet>,
    );
    const handle = screen.getByTestId('sheet-handle', { includeHiddenElements: true });
    await fireEvent(handle, 'responderGrant', touch(0, 0));
    await fireEvent(handle, 'responderMove', touch(10, 1000));
    await fireEvent(handle, 'responderRelease', touch(10, 1000));
    expect(onClose).not.toHaveBeenCalled();
  });

  describe('under reduce motion', () => {
    beforeEach(() => {
      jest.spyOn(AccessibilityInfo, 'isReduceMotionEnabled').mockResolvedValue(true);
    });
    afterEach(() => jest.restoreAllMocks());

    it('still closes on a long drag and stays open on a nudge', async () => {
      const onClose = jest.fn();
      await renderUi(
        <BottomSheet visible onClose={onClose} testID="sheet">
          <NativeText>Body</NativeText>
        </BottomSheet>,
      );
      // Let the reduce-motion answer arrive before dragging.
      await act(async () => {
        await Promise.resolve();
      });
      const handle = screen.getByTestId('sheet-handle', { includeHiddenElements: true });
      await fireEvent(handle, 'responderGrant', touch(0, 0));
      await fireEvent(handle, 'responderMove', touch(10, 1000));
      await fireEvent(handle, 'responderRelease', touch(10, 1000));
      expect(onClose).not.toHaveBeenCalled();

      await fireEvent(handle, 'responderGrant', touch(0, 0));
      await fireEvent(handle, 'responderMove', touch(200, 1300));
      await fireEvent(handle, 'responderRelease', touch(200, 1300));
      expect(onClose).toHaveBeenCalledTimes(1);
    });
  });

  it('decides a swipe by distance or by a quick flick, never upwards', () => {
    expect(shouldDismissSheet(130, 0, 800)).toBe(true);
    expect(shouldDismissSheet(60, 0, 800)).toBe(false);
    expect(shouldDismissSheet(30, 1.2, 800)).toBe(true);
    expect(shouldDismissSheet(10, 1.2, 800)).toBe(false);
    expect(shouldDismissSheet(-200, -2, 800)).toBe(false);
    // On a short screen the distance scales down to a quarter of it.
    expect(shouldDismissSheet(90, 0, 300)).toBe(true);
  });

  it('unmounts after the exit animation', async () => {
    jest.useFakeTimers();
    const { rerender } = await renderUi(
      <BottomSheet visible onClose={jest.fn()}>
        <NativeText>Body</NativeText>
      </BottomSheet>,
    );
    await rerender(
      <BottomSheet visible={false} onClose={jest.fn()}>
        <NativeText>Body</NativeText>
      </BottomSheet>,
    );
    await act(async () => {
      jest.advanceTimersByTime(1000);
    });
    expect(screen.queryByText('Body')).toBeNull();
  });
});

describe('ActionSheet', () => {
  it('lists actions, closes first, then runs the chosen action', async () => {
    const order: string[] = [];
    const onClose = jest.fn(() => order.push('close'));
    const onShare = jest.fn(() => order.push('share'));
    await renderUi(
      <ActionSheet
        visible
        title="Check-in"
        onClose={onClose}
        actions={[
          { key: 'share', label: 'Share', icon: 'share-variant-outline', onPress: onShare },
          { key: 'delete', label: 'Delete', destructive: true, onPress: jest.fn() },
          { key: 'off', label: 'Unavailable', disabled: true, onPress: jest.fn() },
        ]}
      />,
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Share' }));
    expect(order).toEqual(['close', 'share']);
    expect(screen.getByRole('button', { name: 'Unavailable' })).toBeDisabled();
  });

  it('cancel closes without running actions', async () => {
    const onClose = jest.fn();
    const action = jest.fn();
    await renderUi(
      <ActionSheet
        visible
        onClose={onClose}
        actions={[{ key: 'a', label: 'Act', onPress: action }]}
      />,
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Cancel' }));
    expect(onClose).toHaveBeenCalled();
    expect(action).not.toHaveBeenCalled();
  });
});

describe('ThemedRefreshControl', () => {
  it('uses token colors', async () => {
    expect(refreshColors(colors)).toEqual({
      tintColor: colors.primary,
      colors: [colors.primary],
      progressBackgroundColor: colors.surface,
    });
  });

  it('renders inside a scroll view', async () => {
    await renderUi(
      <ScrollView
        testID="list"
        refreshControl={<ThemedRefreshControl refreshing onRefresh={jest.fn()} />}
      />,
    );
    expect(screen.getByTestId('list')).toBeTruthy();
  });
});
