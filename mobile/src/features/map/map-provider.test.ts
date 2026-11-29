import { mapProvider } from './map-provider';

describe('mapProvider', () => {
  it('always uses Google Maps on Android', () => {
    expect(mapProvider('android', {})).toBe('google');
  });

  it('uses Google Maps on iOS only when the build carries the iOS key', () => {
    expect(mapProvider('ios', { googleMapsIos: true })).toBe('google');
    expect(mapProvider('ios', {})).toBeUndefined();
    expect(mapProvider('ios', { googleMapsIos: false })).toBeUndefined();
  });

  it('leaves other platforms on the default provider', () => {
    expect(mapProvider('web', { googleMapsIos: true })).toBeUndefined();
  });
});
