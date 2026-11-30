const { defineConfig, globalIgnores } = require('eslint/config');
const expoConfig = require('eslint-config-expo/flat');
const prettier = require('eslint-config-prettier/flat');

const gezgin = require('./eslint-rules');

module.exports = defineConfig([
  expoConfig,
  prettier,
  globalIgnores(['dist/*', 'src/graphql/*', '.expo/*', 'coverage/*']),
  {
    // Plain Node scripts (CommonJS): Node globals.
    files: ['scripts/**/*.cjs'],
    languageOptions: { globals: { Buffer: 'readonly', __dirname: 'readonly' } },
  },
  {
    // Design-system guard: no raw color, font-size or spacing values outside the theme folder.
    files: ['app/**/*.{ts,tsx,js,jsx}', 'src/**/*.{ts,tsx,js,jsx}'],
    ignores: ['src/ui/theme/**'],
    plugins: { gezgin },
    rules: { 'gezgin/no-raw-style-values': 'error' },
  },
]);
