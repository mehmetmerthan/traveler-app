import { withTimeout } from './timeout';

describe('withTimeout', () => {
  afterEach(() => jest.useRealTimers());

  it('resolves with the value when the promise wins', async () => {
    await expect(withTimeout(Promise.resolve(7), 1000, () => new Error('late'))).resolves.toBe(7);
  });

  it('passes the rejection through', async () => {
    await expect(
      withTimeout(Promise.reject(new Error('boom')), 1000, () => new Error('late')),
    ).rejects.toThrow('boom');
  });

  it('rejects with the timeout error when the timer wins', async () => {
    jest.useFakeTimers();
    const result = withTimeout(new Promise<number>(() => undefined), 1000, () => new Error('late'));
    const assertion = expect(result).rejects.toThrow('late');
    await jest.advanceTimersByTimeAsync(1000);
    await assertion;
  });
});
