'use strict';

const { RuleTester } = require('eslint');

const rule = require('./no-raw-style-values');

// RuleTester uses the Jest globals (describe/it) when they exist.
const tester = new RuleTester({
  languageOptions: {
    ecmaVersion: 2022,
    sourceType: 'module',
    parserOptions: { ecmaFeatures: { jsx: true } },
  },
});

const rawColor = { messageId: 'rawColor' };
const rawNumber = { messageId: 'rawNumber' };
const rawTypeface = { messageId: 'rawTypeface' };

tester.run('no-raw-style-values', rule, {
  valid: [
    // Token usage
    { code: 'const s = { padding: theme.spacing.lg, gap: spacing.md, borderRadius: radii.md };' },
    { code: 'const s = { color: colors.textPrimary, ...textStyles.body };' },
    { code: 'const s = { marginTop: spacing.md * 2, margin: -spacing.sm };' },
    // Zero and the transparent keyword are allowed
    { code: 'const s = { margin: 0, paddingHorizontal: 0, gap: 0, borderRadius: 0 };' },
    { code: "const s = { backgroundColor: 'transparent' };" },
    // Sizes the guard does not cover, and ordinary strings
    { code: 'const s = { width: 120, height: 40, flex: 1, opacity: 0.5 };' },
    { code: "const label = 'white space is fine here'; const c = 'redirect';" },
    { code: '<Icon color={colors.primary} size={sizes.iconMd} />' },
    // Conditional and logical values built from tokens
    { code: 'const s = { color: on ? colors.primary : colors.danger };' },
    { code: 'const s = { padding: big ? spacing.lg : spacing.sm, gap: x && spacing.md };' },
    { code: 'const s = { paddingHorizontal: spacing.xs + spacing.xs, margin: spacing.sm * 2 };' },
    { code: 'const s = { color: on ? 0 : colors.x, padding: on ? 0 : spacing.md };' },
    { code: 'const s = { borderWidth: borderWidths.hairline, letterSpacing: 0 };' },
    { code: 'const s = { ...textStyles.body, fontFamily: theme.fontFamilies.displayBold };' },
    { code: '<Icon size="md" color={on ? colors.primary : colors.textSecondary} />' },
    { code: '<Icon size={sizes.iconMd} />' },
    { code: '<Icon size={compact ? sizes.iconSm : sizes.iconMd} />' },
    { code: '<Icon size={0} />' },
  ],
  invalid: [
    { code: "const s = { color: '#fff' };", errors: [rawColor] },
    { code: "const s = { backgroundColor: '#0A5C7A' };", errors: [rawColor] },
    { code: "const s = { borderColor: 'rgba(0, 0, 0, 0.1)' };", errors: [rawColor] },
    { code: "const s = { color: 'hsl(200, 50%, 40%)' };", errors: [rawColor] },
    { code: "const s = { color: 'red' };", errors: [rawColor] },
    { code: "const s = { tintColor: 'White' };", errors: [rawColor] },
    { code: "const c = '#abcdef';", errors: [rawColor] },
    { code: '<Icon color="blue" />', errors: [rawColor] },
    { code: "<Icon color={'#123456'} />", errors: [rawColor] },
    { code: 'const s = { fontSize: 16 };', errors: [rawNumber] },
    { code: 'const s = { lineHeight: 22 };', errors: [rawNumber] },
    { code: 'const s = { padding: 12 };', errors: [rawNumber] },
    { code: 'const s = { paddingHorizontal: 16, marginTop: 8 };', errors: [rawNumber, rawNumber] },
    {
      code: 'const s = { gap: 8, rowGap: 4, columnGap: 4 };',
      errors: [rawNumber, rawNumber, rawNumber],
    },
    { code: 'const s = { margin: -4 };', errors: [rawNumber] },
    {
      code: 'const s = { borderRadius: 12, borderTopLeftRadius: 8 };',
      errors: [rawNumber, rawNumber],
    },
    { code: "const s = { 'padding': 10 };", errors: [rawNumber] },
    // Nested values
    { code: "const s = { color: on ? 'red' : 'blue' };", errors: [rawColor, rawColor] },
    { code: "const s = { color: on ? colors.x : '#fff' };", errors: [rawColor] },
    { code: "const s = { backgroundColor: ok && 'green' };", errors: [rawColor] },
    { code: "<Icon color={x ? 'red' : colors.y} />", errors: [rawColor] },
    { code: 'const s = { color: `red` };', errors: [rawColor] },
    { code: 'const s = { color: `#abcdef` };', errors: [rawColor] },
    { code: 'const s = { padding: 8 * 2 };', errors: [rawNumber] },
    { code: 'const s = { paddingHorizontal: 4 + 4 };', errors: [rawNumber] },
    { code: 'const s = { gap: big ? 16 : spacing.sm };', errors: [rawNumber] },
    { code: 'const s = { margin: x || 8 };', errors: [rawNumber] },
    // Newly guarded keys
    { code: 'const s = { letterSpacing: 0.5 };', errors: [rawNumber] },
    { code: 'const s = { borderWidth: 1, borderBottomWidth: 2 };', errors: [rawNumber, rawNumber] },
    { code: "const s = { fontFamily: 'Arial' };", errors: [rawTypeface] },
    { code: "const s = { fontWeight: '700' };", errors: [rawTypeface] },
    { code: 'const s = { fontWeight: 600 };', errors: [rawTypeface] },
    {
      code: "const s = { fontFamily: bold ? 'Figtree_700Bold' : theme.x };",
      errors: [rawTypeface],
    },
    // JSX props
    { code: '<Icon size={24} />', errors: [rawNumber] },
    { code: '<Icon size={compact ? 16 : sizes.iconMd} />', errors: [rawNumber] },
    { code: '<Text fontSize={12} />', errors: [rawNumber] },
  ],
});
