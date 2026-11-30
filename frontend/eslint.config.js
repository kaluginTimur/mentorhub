// @ts-check
const eslint = require('@eslint/js');
const { defineConfig } = require('eslint/config');
const tseslint = require('typescript-eslint');
const angular = require('angular-eslint');
const betterTailwind = require('eslint-plugin-better-tailwindcss');

const PROVIDE_ROOT_URL_SELECTOR =
  'CallExpression[callee.name="provideApiConfiguration"] > :matches(Literal[value="/"], TemplateLiteral[quasis.length=1][quasis.0.value.cooked="/"]):first-child';
const PROVIDE_ROOT_URL_MESSAGE =
  "provideApiConfiguration('/') produces request URLs like //api/...: contract paths already start with /api. Use provideApiConfiguration('').";

const tailwindSettings = {
  'better-tailwindcss': {
    entryPoint: 'src/styles/tailwind.css',
    selectors: {
      extends: [
        { kind: 'callee', name: '^hlm$', match: [{ type: 'strings' }] },
        {
          kind: 'variable',
          name: '^[A-Z_]*CLASS(ES)?$',
          match: [{ type: 'strings' }, { type: 'objectValues' }],
        },
        // Spartan's `classes(() => '...')` and `@Component({ host: { class: '...' } })`.
        {
          kind: 'callee',
          name: '^classes$',
          match: [
            { type: 'anonymousFunctionReturn', match: [{ type: 'strings' }] },
            { type: 'strings' },
          ],
        },
        {
          kind: 'callee',
          name: '^Component$',
          match: [{ type: 'objectValues', path: '^host\\.class$' }],
        },
      ],
    },
  },
};
const COLOR_VALUE =
  '(#[0-9a-fA-F]{3,8}\\b|(?<![a-z-])(rgba?|hsla?|hwb|lab|lch|oklab|oklch|color)\\()';
const LITERAL_COLOR_MESSAGE =
  'Literal color. Use semantic theme tokens (bg-primary, text-foreground, border-border, var(--primary), ...) so a rebrand stays a theme change in src/styles/tailwind.css.';
const LITERAL_FONT_MESSAGE =
  'Literal font-family. Use typography tokens (font-sans, font-display, font-mono, var(--font-sans), ...) defined in src/styles/tailwind.css.';
const colorUtilities =
  '(bg|text|border|border-[xytrblse]|outline|ring|ring-offset|fill|stroke|shadow|inset-shadow|drop-shadow|accent|caret|decoration|divide|placeholder|from|via|to)';
// Patterns match a whole class token, variants and `!` included.
const CLASS_START = '(?:^|:)!?';
const tailwindRules = {
  'better-tailwindcss/no-restricted-classes': [
    'error',
    {
      restrict: [
        {
          pattern: `${CLASS_START}${colorUtilities}-\\[[^\\]]*${COLOR_VALUE}`,
          message: LITERAL_COLOR_MESSAGE,
        },
        {
          pattern: `${CLASS_START}\\[(color|background(-color)?|border(-[a-z]+)*|outline(-color)?|fill|stroke|box-shadow|text-shadow|caret-color|accent-color):[^\\]]*${COLOR_VALUE}`,
          message: LITERAL_COLOR_MESSAGE,
        },
        { pattern: `${CLASS_START}font-\\[(?!\\d)`, message: LITERAL_FONT_MESSAGE },
        { pattern: `${CLASS_START}\\[font(-family)?:`, message: LITERAL_FONT_MESSAGE },
      ],
    },
  ],
  'better-tailwindcss/no-unknown-classes': 'error',
  'better-tailwindcss/no-conflicting-classes': 'error',
  'better-tailwindcss/no-deprecated-classes': 'error',
};

module.exports = defineConfig([
  { ignores: ['src/app/core/api/**'] },
  {
    files: ['**/*.ts'],
    extends: [
      eslint.configs.recommended,
      tseslint.configs.recommended,
      tseslint.configs.stylistic,
      angular.configs.tsRecommended,
    ],
    processor: angular.processInlineTemplates,
    languageOptions: {
      parserOptions: { projectService: true, tsconfigRootDir: __dirname },
    },
    rules: {
      '@typescript-eslint/no-deprecated': 'error',
      '@angular-eslint/directive-selector': [
        'error',
        {
          type: 'attribute',
          prefix: 'app',
          style: 'camelCase',
        },
      ],
      '@angular-eslint/component-selector': [
        'error',
        {
          type: 'element',
          prefix: 'app',
          style: 'kebab-case',
        },
      ],
      '@angular-eslint/prefer-host-metadata-property': 'error',
      '@angular-eslint/prefer-service-decorator': 'error',
    },
  },
  {
    files: ['**/*.ts'],
    ignores: ['**/*.spec.ts'],
    rules: {
      'no-restricted-syntax': [
        'error',
        {
          selector: PROVIDE_ROOT_URL_SELECTOR,
          message: PROVIDE_ROOT_URL_MESSAGE,
        },
        {
          selector:
            'Decorator > CallExpression[callee.name="Component"] Property[key.name=/^(styles|styleUrls?)$/]',
          message:
            'No component stylesheets: style with Tailwind classes and semantic theme tokens; src/styles/tailwind.css is the only place for colors and fonts.',
        },
      ],
    },
  },
  {
    // Type-checked rules for the application code only; tests and their data stay on the rules above.
    files: ['**/*.ts'],
    ignores: ['**/*.spec.ts', '**/test-data.ts', 'src/app/core/testing/**', 'src/app/shared/ui/**'],
    extends: [tseslint.configs.recommendedTypeChecked],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              regex: '^\\.\\.?/((.*/)?core/)?testing(/|$)',
              message: 'Test helpers under core/testing may only be imported in tests.',
            },
          ],
        },
      ],
    },
  },
  {
    files: ['**/*.spec.ts'],
    rules: {
      '@typescript-eslint/no-explicit-any': 'error',
      'no-restricted-syntax': [
        'error',
        {
          selector: 'ObjectExpression > Property[key.name="provide"][value.name="Api"]',
          message:
            'Use provideApiStub(createApiStub()) from core/testing/api-stub instead of mocking Api directly.',
        },
        {
          selector:
            'NewExpression[callee.name="HttpErrorResponse"]:has(Property[key.name="error"])',
          message:
            'Use problemError(...) from core/testing/problem-error instead of constructing HttpErrorResponse with an untyped error body.',
        },
        {
          selector: 'TSAsExpression[typeAnnotation.type="TSNeverKeyword"]',
          message: 'Do not cast with `as never` in tests.',
        },
        { selector: PROVIDE_ROOT_URL_SELECTOR, message: PROVIDE_ROOT_URL_MESSAGE },
        {
          selector: 'ImportSpecifier[imported.name=/^(setTimeout|setInterval)$/]',
          message:
            'No fixed waits in tests: use vi.waitFor, fake timers (vi.useFakeTimers) or whenStable() (docs/development/frontend.md).',
        },
        {
          selector:
            'CallExpression[callee.name=/^(setTimeout|setInterval)$/], CallExpression[callee.property.name=/^(setTimeout|setInterval|waitForTimeout)$/], CallExpression[callee.name="waitForTimeout"]',
          message:
            'No fixed waits in tests: use vi.waitFor, fake timers (vi.useFakeTimers) or whenStable() (docs/development/frontend.md).',
        },
      ],
    },
  },
  {
    files: ['src/app/shared/ui/**/*.ts'],
    rules: {
      '@angular-eslint/directive-selector': [
        'error',
        {
          type: 'attribute',
          prefix: 'hlm',
          style: 'camelCase',
        },
      ],
      '@angular-eslint/component-selector': [
        'error',
        {
          type: 'element',
          prefix: 'hlm',
          style: 'kebab-case',
        },
      ],
      '@typescript-eslint/consistent-type-definitions': 'off',
      '@angular-eslint/no-input-rename': 'off',
      '@angular-eslint/prefer-service-decorator': 'off',
    },
  },
  {
    // Inline templates of .ts files are linted as virtual .html files, so the template rules live here.
    files: ['**/*.ts', '**/*.html'],
    plugins: { 'better-tailwindcss': betterTailwind },
    settings: tailwindSettings,
    rules: tailwindRules,
  },
  {
    files: ['**/*.html'],
    extends: [angular.configs.templateRecommended, angular.configs.templateAccessibility],
    rules: {
      'no-restricted-syntax': [
        'error',
        {
          selector: `TextAttribute[name="style"][value=/${COLOR_VALUE}|font-family|font:/i]`,
          message: `${LITERAL_COLOR_MESSAGE} (Also no font-family in style attributes.)`,
        },
        {
          selector: `BoundAttribute[name=/^(color|background|background-color|border.*|outline.*|fill|stroke|box-shadow|text-shadow|caret-color|accent-color)$/] LiteralPrimitive[value=/${COLOR_VALUE}/]`,
          message: LITERAL_COLOR_MESSAGE,
        },
        {
          selector: 'BoundAttribute[name="font-family"] LiteralPrimitive',
          message: LITERAL_FONT_MESSAGE,
        },
      ],
      '@angular-eslint/template/prefer-class-binding': 'error',
      '@angular-eslint/template/prefer-style-binding': 'error',
    },
  },
]);
