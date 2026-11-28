import { DEFAULT_API_URL, resolveApiUrl } from './config';

describe('resolveApiUrl', () => {
  it('defaults to the local backend when unset or empty', () => {
    expect(resolveApiUrl(undefined)).toBe(DEFAULT_API_URL);
    expect(resolveApiUrl('')).toBe('http://127.0.0.1:58080');
  });

  it('keeps a configured URL and removes trailing slashes', () => {
    expect(resolveApiUrl('https://api.example.test/')).toBe('https://api.example.test');
  });
});
