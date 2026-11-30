import createConfig from '../../../app.config';
import { colors } from './colors';

type PluginTuple = [string, Record<string, unknown>];

describe('app.config.ts native colors', () => {
  const config = createConfig({ config: {} } as any);

  it('uses the light interface style that matches the light-only theme', () => {
    expect(config.userInterfaceStyle).toBe('light');
  });

  it('uses theme tokens for the splash and adaptive icon backgrounds', () => {
    const splash = (config.plugins as unknown[]).find(
      (plugin): plugin is PluginTuple =>
        Array.isArray(plugin) && plugin[0] === 'expo-splash-screen',
    );
    expect(splash?.[1].backgroundColor).toBe(colors.canvas);
    // No dark splash in the config: it would turn the iOS interface style to automatic (4.4).
    expect(splash?.[1].dark).toBeUndefined();
    // The adaptive icon is the blue brand tile (P6-06), the same as the iOS icon.
    expect(config.android?.adaptiveIcon?.backgroundColor).toBe(colors.primary);
  });
});
