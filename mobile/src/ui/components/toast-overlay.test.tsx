import { act, fireEvent, screen } from '@testing-library/react-native';
import { useState } from 'react';
import { Text as NativeText } from 'react-native';

import { BottomSheet } from './bottom-sheet';
import { Dialog } from './dialog';
import { renderUi } from './test-utils';
import { ToastProvider, useToast } from './toast';

/**
 * A React Native Modal draws in its own native window above the app, so a toast at the root
 * would be hidden behind an open Dialog or sheet. The toast must therefore be rendered INSIDE
 * the open overlay (the topmost one), and only once.
 */
function Harness({ sheet = false }: { sheet?: boolean }) {
  const toast = useToast();
  const [open, setOpen] = useState(true);
  return (
    <>
      <NativeText testID="show" onPress={() => toast.show({ message: 'Saved', durationMs: 60000 })}>
        show
      </NativeText>
      <NativeText testID="close" onPress={() => setOpen(false)}>
        close
      </NativeText>
      {sheet ? (
        <BottomSheet visible={open} title="Sheet" onClose={() => setOpen(false)} testID="overlay">
          <NativeText>content</NativeText>
        </BottomSheet>
      ) : (
        <Dialog
          visible={open}
          title="Dialog"
          onConfirm={() => setOpen(false)}
          onCancel={() => setOpen(false)}
          testID="overlay"
        />
      )}
    </>
  );
}

type HostElement = ReturnType<typeof screen.getByTestId>;

function isInsideModal(element: HostElement): boolean {
  for (let node: HostElement | null = element; node; node = node.parent) {
    if (node.type === 'Modal') return true;
  }
  return false;
}

describe('toast above overlays', () => {
  afterEach(() => jest.useRealTimers());

  it('is visible inside an open Dialog, exactly once', async () => {
    await renderUi(
      <ToastProvider>
        <Harness />
      </ToastProvider>,
    );
    await fireEvent.press(screen.getByTestId('show'));
    expect(screen.getAllByTestId('toast', { includeHiddenElements: true })).toHaveLength(1);
    expect(isInsideModal(screen.getByTestId('toast', { includeHiddenElements: true }))).toBe(true);
  });

  it('is visible inside an open BottomSheet, exactly once', async () => {
    await renderUi(
      <ToastProvider>
        <Harness sheet />
      </ToastProvider>,
    );
    await fireEvent.press(screen.getByTestId('show'));
    expect(screen.getAllByTestId('toast', { includeHiddenElements: true })).toHaveLength(1);
    expect(isInsideModal(screen.getByTestId('toast', { includeHiddenElements: true }))).toBe(true);
  });

  it('moves back to the root when the overlay closes, and stays at the root without overlays', async () => {
    await renderUi(
      <ToastProvider>
        <Harness />
      </ToastProvider>,
    );
    await fireEvent.press(screen.getByTestId('show'));
    await fireEvent.press(screen.getByTestId('close'));
    await act(async () => undefined);
    expect(screen.queryByTestId('overlay')).toBeNull();
    expect(screen.getAllByTestId('toast', { includeHiddenElements: true })).toHaveLength(1);
    expect(isInsideModal(screen.getByTestId('toast'))).toBe(false);
  });

  it('works without a ToastProvider (overlays render nothing extra)', async () => {
    await renderUi(
      <Dialog visible title="Plain" onConfirm={() => undefined} onCancel={() => undefined} />,
    );
    expect(screen.queryByTestId('toast')).toBeNull();
    expect(screen.getByText('Plain')).toBeTruthy();
  });
});
