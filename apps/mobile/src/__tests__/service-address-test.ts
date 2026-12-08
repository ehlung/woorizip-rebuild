/**
 * @jest-environment node
 */
import { readdirSync, readFileSync, statSync } from 'node:fs';
import path from 'node:path';

/**
 * A-29: 앱과 공유 패키지 코드에 서비스 주소(http(s)://, ws(s)://, IP, localhost)를 문자열로 쓰지 않는다. 서버 주소는
 * EXPO_PUBLIC_API_URL로 받는다(ADR 0006, ADR 0014). 테스트 코드와 주석은 앱에 들어가지 않으므로 보지 않는다. API 서버
 * 코드는 apps/api의 ServiceAddressTest가 본다.
 */
const repo = path.resolve(__dirname, '../../../..');
const sources = ['apps/mobile/app', 'apps/mobile/src', 'packages/api-client/src', 'packages/core/src', 'packages/design-tokens/src'];

const stringLiteral = /(['"`])((?:\\.|(?!\1)[^\\\n])*)\1/g;
const address = /^(?:https?|wss?):\/\/|(?:^|[^\d.])(?:\d{1,3}\.){3}\d{1,3}(?:[^\d.]|$)|\blocalhost\b/;

function codeFiles(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const file = path.join(dir, name);
    if (statSync(file).isDirectory()) {
      return name === '__tests__' || name === 'node_modules' ? [] : codeFiles(file);
    }
    return /\.(ts|tsx|js|jsx)$/.test(name) && !/-test\.(ts|tsx)$/.test(name) ? [file] : [];
  });
}

function withoutComments(code: string): string {
  return code.replace(/\/\*[\s\S]*?\*\//g, '').replace(/(^|[^:'"`\\])\/\/.*$/gm, '$1');
}

test('A-29 코드 안에 서비스 주소를 문자열로 쓰지 않는다', () => {
  const found = sources
    .flatMap((dir) => codeFiles(path.join(repo, dir)))
    .flatMap((file) =>
      [...withoutComments(readFileSync(file, 'utf8')).matchAll(stringLiteral)]
        .map((match) => match[2])
        .filter((text) => address.test(text))
        .map((text) => `${path.relative(repo, file)}: ${text}`),
    );

  expect(found).toEqual([]);
});
