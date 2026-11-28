import { act, renderHook } from '@testing-library/react-native';
import { AppState } from 'react-native';

import type { PermissionHelper, PermissionState } from './permissions';
import { usePermission } from './use-permission';

function fakeHelper(initial: PermissionState, afterRequest: PermissionState) {
  let current = initial;
  const helper: PermissionHelper = {
    kind: 'location',
    get: jest.fn(() => Promise.resolve(current)),
    request: jest.fn(() => {
      current = afterRequest;
      return Promise.resolve(current);
    }),
  };
  return { helper, set: (next: PermissionState) => (current = next) };
}

describe('usePermission', () => {
  it('reads the state, then requests and exposes the result', async () => {
    const { helper } = fakeHelper('undetermined', 'granted');
    const { result } = await renderHook(() => usePermission(helper));
    await act(async () => undefined);
    expect(result.current.state).toBe('undetermined');

    await act(async () => {
      await result.current.request();
    });
    expect(result.current.state).toBe('granted');
    expect(helper.request).toHaveBeenCalledTimes(1);
  });

  it('re-reads the state when the app returns to the foreground (granted in the settings)', async () => {
    let listener: ((state: string) => void) | undefined;
    jest.spyOn(AppState, 'addEventListener').mockImplementation(((
      _type: string,
      handler: (state: string) => void,
    ) => {
      listener = handler;
      return { remove: jest.fn() };
    }) as unknown as typeof AppState.addEventListener);

    const { helper, set } = fakeHelper('blocked', 'blocked');
    const { result } = await renderHook(() => usePermission(helper));
    await act(async () => undefined);
    expect(result.current.state).toBe('blocked');

    set('granted');
    await act(async () => listener?.('active'));
    expect(result.current.state).toBe('granted');
  });

  it('treats a failing native call as a denial instead of crashing', async () => {
    const helper: PermissionHelper = {
      kind: 'camera',
      get: () => Promise.resolve('undetermined'),
      request: () => Promise.reject(new Error('native failure')),
    };
    const { result } = await renderHook(() => usePermission(helper));
    await act(async () => {
      expect(await result.current.request()).toBe('denied');
    });
    expect(result.current.state).toBe('denied');
  });
});
