import { act, renderHook } from '@testing-library/react-native';
import { useFonts } from 'expo-font';

import { fontAssets, useAppFonts } from './fonts';
import { fontFamilies, fontLoadTimeoutMs } from './typography';

jest.mock('expo-font', () => ({ useFonts: jest.fn() }));
const mockUseFonts = jest.mocked(useFonts);

describe('useAppFonts', () => {
  beforeEach(() => {
    jest.useFakeTimers();
  });
  afterEach(() => {
    jest.useRealTimers();
    jest.resetAllMocks();
  });

  it('registers one bundled file for every font family token', () => {
    expect(Object.keys(fontAssets).sort()).toEqual(Object.values(fontFamilies).sort());
  });

  it('is ready without failure when the fonts loaded', async () => {
    mockUseFonts.mockReturnValue([true, null]);
    const { result } = await renderHook(() => useAppFonts());
    expect(result.current).toEqual({ ready: true, failed: false });
  });

  it('is ready but failed when loading errors, so the app opens with system fonts', async () => {
    mockUseFonts.mockReturnValue([false, new Error('font file missing')]);
    const { result } = await renderHook(() => useAppFonts());
    expect(result.current).toEqual({ ready: true, failed: true });
  });

  it('keeps waiting while loading, then gives up after the timeout', async () => {
    mockUseFonts.mockReturnValue([false, null]); // never resolves
    const { result } = await renderHook(() => useAppFonts());
    expect(result.current).toEqual({ ready: false, failed: false });

    await act(async () => {
      jest.advanceTimersByTime(fontLoadTimeoutMs - 1);
    });
    expect(result.current.ready).toBe(false);

    await act(async () => {
      jest.advanceTimersByTime(1);
    });
    expect(result.current).toEqual({ ready: true, failed: true });
  });

  it('uses a timeout of a few seconds', () => {
    expect(fontLoadTimeoutMs).toBeGreaterThanOrEqual(2000);
    expect(fontLoadTimeoutMs).toBeLessThanOrEqual(6000);
  });
});
