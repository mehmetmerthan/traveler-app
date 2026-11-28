import type { CodegenConfig } from '@graphql-codegen/cli';

/**
 * Typed GraphQL documents generated from the backend schema files (never introspection).
 * `CODEGEN_OUTPUT_DIR` lets `npm run codegen:check` generate into a temporary folder.
 */
const config: CodegenConfig = {
  schema: '../backend/src/main/resources/graphql/**/*.graphqls',
  documents: ['src/**/*.{ts,tsx}', '!src/graphql/**'],
  generates: {
    [process.env.CODEGEN_OUTPUT_DIR ?? 'src/graphql/']: {
      preset: 'client',
      presetConfig: { fragmentMasking: false },
      config: {
        scalars: { DateTime: 'string' },
        useTypeImports: true,
        enumsAsTypes: true,
      },
    },
  },
};

export default config;
