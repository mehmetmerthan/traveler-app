import { act, renderHook } from '@testing-library/react-native';

import { useLeaveGuard } from './use-leave-guard';

type Removal = { data: { action: unknown }; repeat: () => void };

const mockGuard: { prevent: boolean; callback?: (event: Removal) => void } = { prevent: false };
const mockDisable = jest.fn();
jest.mock('expo-router', () => ({
  usePreventRemove: (prevent: boolean, callback?: (event: Removal) => void) => {
    mockGuard.prevent = prevent;
    mockGuard.callback = callback;
    return mockDisable;
  },
}));

const repeat = jest.fn();
const hold = () => mockGuard.callback?.({ data: { action: { type: 'GO_BACK' } }, repeat });

beforeEach(() => {
  jest.clearAllMocks();
  mockGuard.prevent = false;
});

describe('useLeaveGuard', () => {
  it('holds navigation only while there are unsaved changes', async () => {
    const { rerender } = await renderHook(({ dirty }: { dirty: boolean }) => useLeaveGuard(dirty), {
      initialProps: { dirty: false },
    });
    expect(mockGuard.prevent).toBe(false);
    await rerender({ dirty: true });
    expect(mockGuard.prevent).toBe(true);
  });

  it('asks when navigation is held, and continues it on discard', async () => {
    const { result } = await renderHook(() => useLeaveGuard(true));
    expect(result.current.confirmOpen).toBe(false);
    await act(async () => hold());
    expect(result.current.confirmOpen).toBe(true);
    await act(async () => result.current.discard());
    expect(result.current.confirmOpen).toBe(false);
    expect(repeat).toHaveBeenCalledTimes(1);
  });

  it('cancels the held navigation on stay', async () => {
    const { result } = await renderHook(() => useLeaveGuard(true));
    await act(async () => hold());
    await act(async () => result.current.stay());
    expect(result.current.confirmOpen).toBe(false);
    expect(repeat).not.toHaveBeenCalled();
    expect(mockGuard.prevent).toBe(true);
  });

  it('lets the next navigation through after a save', async () => {
    const { result } = await renderHook(() => useLeaveGuard(true));
    await act(async () => result.current.allowLeave());
    expect(mockDisable).toHaveBeenCalledTimes(1);
    expect(mockGuard.prevent).toBe(false);
  });
});
