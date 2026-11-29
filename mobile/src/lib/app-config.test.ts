import type { ConfigContext, ExpoConfig } from 'expo/config';

type PluginTuple = [string, Record<string, unknown>];

/** Loads `app.config.ts` with the given map key variables (unset when `undefined`). */
function loadConfig(keys: { android?: string; ios?: string }): ExpoConfig {
  const saved = {
    android: process.env.GOOGLE_MAPS_ANDROID_API_KEY,
    ios: process.env.GOOGLE_MAPS_IOS_API_KEY,
  };
  const restore = (name: string, value: string | undefined) => {
    if (value === undefined) delete process.env[name];
    else process.env[name] = value;
  };
  restore('GOOGLE_MAPS_ANDROID_API_KEY', keys.android);
  restore('GOOGLE_MAPS_IOS_API_KEY', keys.ios);
  try {
    let config: ExpoConfig | undefined;
    jest.isolateModules(() => {
      // eslint-disable-next-line @typescript-eslint/no-require-imports -- isolateModules needs a synchronous load
      const factory = require('../../app.config').default as (context: ConfigContext) => ExpoConfig;
      config = factory({ config: {} } as ConfigContext);
    });
    return config as ExpoConfig;
  } finally {
    restore('GOOGLE_MAPS_ANDROID_API_KEY', saved.android);
    restore('GOOGLE_MAPS_IOS_API_KEY', saved.ios);
  }
}

const mapsPlugin = (config: ExpoConfig) =>
  (config.plugins as unknown[]).find(
    (plugin): plugin is PluginTuple => Array.isArray(plugin) && plugin[0] === 'react-native-maps',
  );

describe('app.config.ts maps', () => {
  it('builds without any map key: the plugin has no keys and iOS stays off the Google SDK', () => {
    const config = loadConfig({});
    const plugin = mapsPlugin(config);
    expect(plugin).toBeDefined();
    expect(plugin?.[1].androidGoogleMapsApiKey).toBeUndefined();
    expect(plugin?.[1].iosGoogleMapsApiKey).toBeUndefined();
    expect(config.extra?.googleMapsIos).toBe(false);
  });

  it('treats an empty variable as no key', () => {
    const config = loadConfig({ android: '', ios: '' });
    expect(mapsPlugin(config)?.[1].androidGoogleMapsApiKey).toBeUndefined();
    expect(config.extra?.googleMapsIos).toBe(false);
  });

  it('passes keys to the plugin from the build environment, never into the app bundle', () => {
    const config = loadConfig({ android: 'android-key', ios: 'ios-key' });
    const options = mapsPlugin(config)?.[1];
    expect(options?.androidGoogleMapsApiKey).toBe('android-key');
    expect(options?.iosGoogleMapsApiKey).toBe('ios-key');
    expect(config.extra?.googleMapsIos).toBe(true);
    expect(JSON.stringify(config.extra)).not.toContain('ios-key');
  });
});
