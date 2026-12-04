// @ts-check
const eslint = require('@eslint/js');
const { defineConfig } = require('eslint/config');
const tseslint = require('typescript-eslint');
const angular = require('angular-eslint');
const boundaries = require('eslint-plugin-boundaries');
const eslintConfigPrettier = require('eslint-config-prettier/flat');

module.exports = defineConfig([
  // Generated OpenAPI client (npm run generate-api): not hand-written, not linted.
  { ignores: ['src/app/core/api/generated/**', 'dist/**', '.angular/**', 'storybook-static/**'] },
  {
    files: ['**/*.ts'],
    extends: [
      eslint.configs.recommended,
      tseslint.configs.recommended,
      tseslint.configs.stylistic,
      angular.configs.tsRecommended,
    ],
    processor: angular.processInlineTemplates,
    rules: {
      '@angular-eslint/directive-selector': ['error', { type: 'attribute', prefix: 'app', style: 'camelCase' }],
      '@angular-eslint/component-selector': ['error', { type: 'element', prefix: 'app', style: 'kebab-case' }],
    },
  },
  // Design-system components carry the ds- prefix (shared/ui only)
  {
    files: ['src/app/shared/ui/**/*.ts'],
    rules: {
      '@angular-eslint/directive-selector': ['error', { type: 'attribute', prefix: 'ds', style: 'camelCase' }],
      '@angular-eslint/component-selector': ['error', { type: ['element', 'attribute'], prefix: 'ds', style: 'kebab-case' }],
    },
  },
  // Layer dependency rules: the table in src/app/README.md, enforced.
  {
    files: ['src/**/*.ts'],
    plugins: { boundaries },
    settings: {
      'boundaries/elements': [
        { type: 'core', pattern: 'src/app/core' },
        { type: 'shared', pattern: 'src/app/shared' },
        { type: 'feature', pattern: 'src/app/features/*', capture: ['feature'] },
        { type: 'shell', pattern: 'src/app/shell' },
      ],
      'boundaries/files': [{ category: 'app-root', pattern: 'src/app/*' }],
      'boundaries/dependency-nodes': ['import', 'dynamic-import'],
      'import/resolver': { typescript: { alwaysTryTypes: true, project: 'tsconfig.json' } },
    },
    rules: {
      'boundaries/dependencies': [
        'error',
        {
          default: 'disallow',
          message: 'This import breaks the layer dependency rules, see src/app/README.md',
          policies: [
            { from: { element: { type: 'shared' } }, allow: [{ to: { element: { type: 'shared' } } }] },
            { from: { element: { type: 'core' } }, allow: [{ to: { element: { types: { anyOf: ['core', 'shared'] } } } }] },
            {
              from: { element: { type: 'feature' } },
              allow: [
                { to: { element: { type: 'feature', captured: { feature: '{{ from.element.captured.feature }}' } } } },
                { to: { element: { types: { anyOf: ['core', 'shared'] } } } },
              ],
            },
            {
              from: { element: { type: 'shell' } },
              allow: [{ to: { element: { types: { anyOf: ['core', 'shared', 'feature', 'shell'] } } } }],
            },
            {
              from: { file: { categories: 'app-root' } },
              allow: [
                { to: { element: { types: { anyOf: ['core', 'shared', 'feature', 'shell'] } } } },
                { to: { file: { categories: 'app-root' } } },
              ],
            },
          ],
        },
      ],
    },
  },
  {
    files: ['**/*.html'],
    extends: [angular.configs.templateRecommended, angular.configs.templateAccessibility],
    // `x != null` is the template idiom for "neither null nor undefined".
    rules: { '@angular-eslint/template/eqeqeq': ['error', { allowNullOrUndefined: true }] },
  },
  eslintConfigPrettier,
]);
