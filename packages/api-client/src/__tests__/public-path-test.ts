/**
 * @jest-environment node
 */
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { PUBLIC_PATH_PREFIX } from '../http';

type Operation = { security?: unknown[] };
type Spec = { paths: Record<string, Record<string, Operation>> };

/**
 * 공통 HTTP 계층은 /auth/ 아래 요청에 토큰을 붙이지 않고 401에도 재발급하지 않는다. 이 규칙이 서버 명세와 맞는지 본다.
 * 명세에서 인증을 요구하지 않는 API(security: [])는 모두 /auth/ 아래에 있어야 하고, /auth/ 아래 API는 모두 인증을 요구하지
 * 않아야 한다.
 */
test('인증 없이 쓰는 API는 모두 /auth/ 아래에 있고, /auth/ 아래 API는 모두 인증 없이 쓴다', () => {
  const spec = JSON.parse(readFileSync(path.join(__dirname, '../../openapi.json'), 'utf8')) as Spec;
  const operations = Object.entries(spec.paths).flatMap(([url, methods]) =>
    Object.entries(methods).map(([method, operation]) => ({
      name: `${method.toUpperCase()} ${url}`,
      isPublic: Array.isArray(operation.security) && operation.security.length === 0,
      underPrefix: url.startsWith(PUBLIC_PATH_PREFIX),
    })),
  );

  expect(operations.filter((operation) => operation.isPublic !== operation.underPrefix)).toEqual([]);
  expect(operations.filter((operation) => operation.isPublic).length).toBeGreaterThan(0);
});
