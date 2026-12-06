// ESLint 설정 (Expo 문서 "Using ESLint", eslint-config-expo flat config).
const { defineConfig, globalIgnores } = require('eslint/config');
const expoConfig = require('eslint-config-expo/flat');

/**
 * 화면과 컴포넌트에 색상이나 간격, 크기 숫자를 직접 쓰지 못하게 막는다(ADR 0015, 04-evaluation A-72). 값은
 * @woorizip/design-tokens의 토큰을 useTheme()으로 읽는다. 기존 화면에서 테마에 없는 이름을 쓰거나 기준에 못 미치는 값을
 * 넣어도 아무 경고가 없던 문제(P-22, P-23)를 개발 중에 드러낸다.
 */
const sizedStyleKeys =
  '^(margin|padding)(Top|Bottom|Left|Right|Horizontal|Vertical|Start|End)?$|' +
  '^(gap|rowGap|columnGap|fontSize|lineHeight|letterSpacing|width|height|minWidth|minHeight|maxWidth|maxHeight|' +
  'borderRadius|top|right|bottom|left|borderWidth)$';

const rawStyleValues = [
  {
    selector: 'Literal[value=/^#([0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$/]',
    message: '색상 값을 직접 쓰지 말고 useTheme().color의 토큰을 쓰세요(ADR 0015).',
  },
  {
    selector: 'Literal[value=/^(rgb|rgba|hsl|hsla)\\(/i]',
    message: '색상 값을 직접 쓰지 말고 useTheme().color의 토큰을 쓰세요(ADR 0015).',
  },
  {
    selector: `Property[key.name=/${sizedStyleKeys}/] > Literal[raw=/^[0-9]*\\.?[0-9]+$/][value!=0]`,
    message: '간격이나 크기 숫자를 직접 쓰지 말고 useTheme().size의 토큰을 쓰세요(ADR 0015).',
  },
  {
    selector: 'JSXAttribute[name.name=/^(size|width|height|hitSlop)$/] > JSXExpressionContainer > Literal[raw=/^[0-9]/]',
    message: '크기 숫자를 직접 쓰지 말고 useTheme().size의 토큰을 쓰세요(ADR 0015).',
  },
];

module.exports = defineConfig([
  globalIgnores(['dist/*', '.expo/*']),
  expoConfig,
  {
    files: ['jest.setup.js'],
    languageOptions: { globals: { jest: 'readonly' } },
  },
  {
    files: ['app/**/*.{ts,tsx}', 'src/**/*.{ts,tsx}'],
    // 테스트와 테스트 도우미(가상 화면 크기 같은 고정값)는 화면 코드가 아니다.
    ignores: ['**/__tests__/**', 'src/test-utils.tsx'],
    rules: {
      'no-restricted-syntax': ['error', ...rawStyleValues],
    },
  },
]);

module.exports.rawStyleValues = rawStyleValues;
