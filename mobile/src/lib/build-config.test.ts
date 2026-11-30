import fs from 'node:fs';
import path from 'node:path';

import type { ConfigContext, ExpoConfig } from 'expo/config';

import { colors } from '@/ui/theme/colors';

const root = path.resolve(__dirname, '../..');
const readJson = (file: string) => JSON.parse(fs.readFileSync(path.join(root, file), 'utf8'));

const ENV_NAMES = ['EAS_PROJECT_ID', 'GOOGLE_SERVICES_JSON', 'APP_ENV'] as const;

/** Loads `app.config.ts` with exactly the given build variables set. */
function loadConfig(env: Partial<Record<(typeof ENV_NAMES)[number], string>> = {}): ExpoConfig {
  const saved = Object.fromEntries(ENV_NAMES.map((name) => [name, process.env[name]]));
  for (const name of ENV_NAMES) {
    if (env[name] === undefined) delete process.env[name];
    else process.env[name] = env[name];
  }
  try {
    let config: ExpoConfig | undefined;
    jest.isolateModules(() => {
      // eslint-disable-next-line @typescript-eslint/no-require-imports -- isolateModules needs a synchronous load
      const factory = require('../../app.config').default as (context: ConfigContext) => ExpoConfig;
      config = factory({ config: {} } as ConfigContext);
    });
    return config as ExpoConfig;
  } finally {
    for (const name of ENV_NAMES) {
      if (saved[name] === undefined) delete process.env[name];
      else process.env[name] = saved[name];
    }
  }
}

const plugin = (config: ExpoConfig, name: string) =>
  (config.plugins as unknown[]).find(
    (entry): entry is [string, Record<string, unknown>] =>
      Array.isArray(entry) && entry[0] === name,
  )?.[1];

describe('eas.json build profiles', () => {
  const eas = readJson('eas.json');

  it('has development, preview and production profiles', () => {
    expect(Object.keys(eas.build)).toEqual(
      expect.arrayContaining(['development', 'development-simulator', 'preview', 'production']),
    );
  });

  it('builds a development client for internal distribution, pointed at the host from the emulator', () => {
    expect(eas.build.development.developmentClient).toBe(true);
    expect(eas.build.development.distribution).toBe('internal');
    expect(eas.build.development.android.buildType).toBe('apk');
    expect(eas.build.development.env.APP_ENV).toBe('development');
    expect(eas.build.development.env.EXPO_PUBLIC_API_URL).toBe('http://10.0.2.2:58080');
  });

  it('builds the iOS simulator variant against localhost', () => {
    const simulator = eas.build['development-simulator'];
    expect(simulator.extends).toBe('development');
    expect(simulator.ios.simulator).toBe(true);
    expect(simulator.env.EXPO_PUBLIC_API_URL).toBe('http://localhost:58080');
  });

  it('keeps preview internal and production a store build, both release-like', () => {
    expect(eas.build.preview.distribution).toBe('internal');
    expect(eas.build.preview.developmentClient).toBeUndefined();
    expect(eas.build.preview.env.APP_ENV).toBe('preview');
    expect(eas.build.production.autoIncrement).toBe(true);
    expect(eas.build.production.android.buildType).toBe('app-bundle');
    expect(eas.build.production.env.APP_ENV).toBe('production');
  });

  it('does not hard-code an API address or any secret for release builds', () => {
    for (const name of ['preview', 'production']) {
      expect(eas.build[name].env.EXPO_PUBLIC_API_URL).toBeUndefined();
      expect(eas.build[name].environment).toBe(name);
    }
    expect(JSON.stringify(eas)).not.toMatch(/key|secret|password|token/i);
  });
});

describe('permission texts', () => {
  const tr = readJson('locales/tr.json');
  const en = readJson('locales/en.json');
  const required = [
    'NSLocationWhenInUseUsageDescription',
    'NSCameraUsageDescription',
    'NSPhotoLibraryUsageDescription',
  ];

  it('exist in Turkish and English with the same keys', () => {
    expect(Object.keys(tr).sort()).toEqual(Object.keys(en).sort());
    for (const key of [...required, 'CFBundleDisplayName']) {
      expect(typeof tr[key]).toBe('string');
      expect(typeof en[key]).toBe('string');
    }
  });

  it('say why Gezgin needs the permission, differently in each language', () => {
    for (const key of required) {
      expect(tr[key].length).toBeGreaterThan(30);
      expect(en[key].length).toBeGreaterThan(30);
      expect(tr[key]).not.toBe(en[key]);
      expect(tr[key]).toContain('Gezgin');
      expect(en[key]).toContain('Gezgin');
    }
    expect(en.NSLocationWhenInUseUsageDescription).toMatch(/only while the app is open/);
  });

  it('are wired into the config: locales files and the Turkish plugin defaults', () => {
    const config = loadConfig();
    expect(config.locales).toEqual({ tr: './locales/tr.json', en: './locales/en.json' });
    expect(plugin(config, 'expo-location')?.locationWhenInUsePermission).toBe(
      tr.NSLocationWhenInUseUsageDescription,
    );
    expect(plugin(config, 'expo-image-picker')?.cameraPermission).toBe(tr.NSCameraUsageDescription);
    expect(plugin(config, 'expo-image-picker')?.photosPermission).toBe(
      tr.NSPhotoLibraryUsageDescription,
    );
    expect(plugin(config, 'expo-image-picker')?.microphonePermission).toBe(false);
    expect((config.ios?.infoPlist as Record<string, unknown>).CFBundleDevelopmentRegion).toBe('tr');
  });

  it('declares no Always, motion or Face ID usage text on iOS', () => {
    const config = loadConfig();
    const location = plugin(config, 'expo-location');
    expect(location?.locationAlwaysAndWhenInUsePermission).toBe(false);
    expect(location?.locationAlwaysPermission).toBe(false);
    expect(location?.motionUsagePermission).toBe(false);
    expect(plugin(config, 'expo-secure-store')?.faceIDPermission).toBe(false);
  });

  it('blocks permissions the app never needs on Android', () => {
    const blocked = loadConfig().android?.blockedPermissions ?? [];
    expect(blocked).toEqual(
      expect.arrayContaining([
        'android.permission.RECORD_AUDIO',
        'android.permission.ACCESS_BACKGROUND_LOCATION',
      ]),
    );
    expect(blocked).not.toContain('android.permission.CAMERA');
    expect(blocked).not.toContain('android.permission.ACCESS_FINE_LOCATION');
  });
});

describe('environment-driven values', () => {
  it('builds without any of them: no project id, no Firebase file, local networking allowed', () => {
    const config = loadConfig();
    expect(config.extra?.eas).toBeUndefined();
    expect(config.android?.googleServicesFile).toBeUndefined();
    const plist = config.ios?.infoPlist as Record<string, unknown>;
    expect(plist.NSAppTransportSecurity).toEqual({ NSAllowsLocalNetworking: true });
  });

  it('reads the Expo project id and the Firebase file from the environment', () => {
    const config = loadConfig({ EAS_PROJECT_ID: 'abc-123', GOOGLE_SERVICES_JSON: './g.json' });
    expect(config.extra?.eas).toEqual({ projectId: 'abc-123' });
    expect(config.android?.googleServicesFile).toBe('./g.json');
  });

  it.each(['preview', 'production'])('closes the plain-HTTP exception in a %s build', (appEnv) => {
    const plist = loadConfig({ APP_ENV: appEnv }).ios?.infoPlist as Record<string, unknown>;
    expect(plist.NSAppTransportSecurity).toBeUndefined();
  });

  it('keeps the identity of D-008', () => {
    const config = loadConfig();
    expect(config.name).toBe('Gezgin');
    expect(config.slug).toBe('gezgin');
    expect(config.scheme).toBe('gezgin');
    expect(config.ios?.bundleIdentifier).toBe('com.gezgin.app');
    expect(config.android?.package).toBe('com.gezgin.app');
  });
});

describe('app icon, splash and favicon', () => {
  // eslint-disable-next-line @typescript-eslint/no-require-imports -- a plain Node script
  const brand = require('../../scripts/brand-assets.cjs');
  const config = loadConfig();
  type Asset = { file: string; size: number; layers: unknown[] };

  const referenced = (): string[] => {
    const splash = plugin(config, 'expo-splash-screen') as { image: string };
    const ios = config.ios?.icon as { light: string; dark: string; tinted: string };
    const adaptive = config.android?.adaptiveIcon;
    return [
      config.icon,
      ios.light,
      ios.dark,
      ios.tinted,
      adaptive?.foregroundImage,
      adaptive?.backgroundImage,
      adaptive?.monochromeImage,
      splash.image,
      config.web?.favicon,
      (plugin(config, 'expo-notifications') as { icon: string }).icon,
    ].filter((file): file is string => typeof file === 'string');
  };

  it('uses the theme tokens for the artwork colors', () => {
    expect(brand.PALETTE.canvas).toBe(colors.canvas);
    expect(brand.PALETTE.primary).toBe(colors.primary);
    expect(brand.PALETTE.primarySoft).toBe(colors.primarySoft);
    expect(brand.PALETTE.accent).toBe(colors.accent);
    expect(brand.PALETTE.inverse).toBe(colors.inverse);
    expect(brand.PALETTE.white).toBe(colors.surface);
  });

  it('references only files that exist, and each is produced by the generator', () => {
    const generated = new Set((brand.ASSETS as Asset[]).map((asset) => path.basename(asset.file)));
    for (const ref of referenced()) {
      expect(fs.existsSync(path.join(root, ref))).toBe(true);
      expect(generated.has(path.basename(ref))).toBe(true);
    }
  });

  it('commits a PNG of the declared size and an SVG source for every asset', () => {
    for (const asset of brand.ASSETS as Asset[]) {
      const png = fs.readFileSync(path.join(root, asset.file));
      expect(brand.pngSize(png)).toEqual({ width: asset.size, height: asset.size });
      expect(fs.existsSync(path.join(root, brand.svgFile(asset)))).toBe(true);
    }
  });

  it('keeps the dark splash artwork unwired so iOS stays on the light interface style', () => {
    const config2 = loadConfig();
    expect(config2.userInterfaceStyle).toBe('light');
    expect(plugin(config2, 'expo-splash-screen')?.dark).toBeUndefined();
    expect(fs.existsSync(path.join(root, 'assets/images/splash-icon-dark.png'))).toBe(true);
  });

  it('leaves no Expo template image in assets/images', () => {
    const files = fs.readdirSync(path.join(root, 'assets/images')).sort();
    expect(files).toEqual(
      (brand.ASSETS as Asset[]).map((asset) => path.basename(asset.file)).sort(),
    );
  });

  it('is reproducible: small assets match the generator pixel for pixel', () => {
    for (const asset of (brand.ASSETS as Asset[]).filter((entry) => entry.size <= 96)) {
      const committed = brand.decodePng(fs.readFileSync(path.join(root, asset.file)));
      const fresh = brand.render(asset.layers, asset.size);
      expect(Buffer.from(committed.pixels).equals(Buffer.from(fresh))).toBe(true);
    }
  });

  it('draws the large assets as designed: edge, center and north point colors', () => {
    const pixel = (file: string, x: number, y: number) => {
      const { size, pixels } = brand.decodePng(fs.readFileSync(path.join(root, file)));
      const at = (y * size + x) * 4;
      return [...pixels.slice(at, at + 4)];
    };
    const hex = (value: string) => [1, 3, 5].map((i) => parseInt(value.slice(i, i + 2), 16));
    // Icons are opaque and full-bleed (the system rounds the corners).
    expect(pixel('assets/images/icon.png', 2, 2)).toEqual([...hex(colors.primary), 255]);
    expect(pixel('assets/images/icon-dark.png', 2, 2)).toEqual([...hex(colors.inverse), 255]);
    // The north point of the compass star is the pomegranate accent.
    expect(pixel('assets/images/icon.png', 512, 380)).toEqual([...hex(colors.accent), 255]);
    // Adaptive foreground, monochrome and splash marks are transparent outside the artwork.
    for (const file of [
      'assets/images/android-icon-foreground.png',
      'assets/images/android-icon-monochrome.png',
      'assets/images/splash-icon.png',
      'assets/images/splash-icon-dark.png',
    ]) {
      expect(pixel(file, 2, 2)[3]).toBe(0);
    }
    // The adaptive foreground keeps its artwork inside the 66 percent safe zone (a 676 px circle).
    expect(pixel('assets/images/android-icon-foreground.png', 512 - 340, 512)[3]).toBe(0);
  });
});
