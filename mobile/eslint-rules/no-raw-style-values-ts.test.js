'use strict';

const { RuleTester } = require('eslint');
const tsParser = require('@typescript-eslint/parser');

const rule = require('./no-raw-style-values');

// TypeScript wrappers (as const, as T, satisfies, non-null, angle-bracket assertions).
const tsTester = (jsx) =>
  new RuleTester({
    languageOptions: {
      parser: tsParser,
      ecmaVersion: 2022,
      sourceType: 'module',
      parserOptions: { ecmaFeatures: { jsx } },
    },
  });

const rawColor = { messageId: 'rawColor' };
const rawNumber = { messageId: 'rawNumber' };
const rawTypeface = { messageId: 'rawTypeface' };

tsTester(true).run('no-raw-style-values (TypeScript wrappers)', rule, {
  valid: [
    { code: 'const s = { fontSize: typography.body.fontSize as number };' },
    { code: 'const s = { padding: spacing.md as number, gap: (spacing.sm * 2) as number };' },
    { code: 'const s = { color: (on ? colors.primary : colors.danger) as string };' },
    { code: 'const s = { fontFamily: theme.fontFamilies.displayBold satisfies string };' },
    { code: 'const s = { margin: spacing.lg! };' },
    { code: "const s = { padding: 0 as number, backgroundColor: 'transparent' as const };" },
    { code: '<Icon size={sizes.iconMd as number} color={colors.primary as string} />' },
  ],
  invalid: [
    { code: "const f = { fontWeight: '700' as const };", errors: [rawTypeface] },
    { code: "const f = { fontFamily: 'Arial' as string };", errors: [rawTypeface] },
    { code: 'const f = { fontSize: 14 as number };', errors: [rawNumber] },
    { code: "const f = { color: '#fff' satisfies string };", errors: [rawColor] },
    { code: "const f = { color: 'red' satisfies string };", errors: [rawColor] },
    { code: 'const f = { padding: (8 * 2) as number };', errors: [rawNumber] },
    { code: 'const f = { padding: 8! };', errors: [rawNumber] },
    {
      code: "const f = { color: (on ? 'red' : 'blue') as const };",
      errors: [rawColor, rawColor],
    },
    {
      code: "const f = { fontWeight: (bold ? '700' : '400') as const };",
      errors: [rawTypeface, rawTypeface],
    },
    { code: 'const f = { gap: (big ? 16 : spacing.sm) as number };', errors: [rawNumber] },
    { code: '<Icon size={24 as number} />', errors: [rawNumber] },
    { code: "<Icon color={'red' as string} />", errors: [rawColor] },
  ],
});

tsTester(false).run('no-raw-style-values (angle-bracket assertions)', rule, {
  valid: [{ code: 'const s = { fontSize: <number>typography.body.fontSize };' }],
  invalid: [
    { code: 'const s = { fontSize: <number>14 };', errors: [rawNumber] },
    { code: "const s = { fontWeight: <const>'700' };", errors: [rawTypeface] },
  ],
});
