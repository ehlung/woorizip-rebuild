/**
 * @jest-environment node
 */
import type { TokenResponse } from '../generated/api';
import { apiFetch, configureApiClient, endSession, type RefreshTokenStore, startSession } from '../http';
import { ApiError, NetworkError, ok } from '../result';

const NOW = Date.parse('2026-12-07T00:00:00Z');
const MINUTE = 60_000;

function tokens(access: string, refresh: string, expiresInMs = 15 * MINUTE): TokenResponse {
  return {
    userId: 1,
    accessToken: access,
    accessTokenExpiresAt: new Date(NOW + expiresInMs).toISOString(),
    refreshToken: refresh,
    refreshTokenExpiresAt: new Date(NOW + 30 * 24 * 60 * MINUTE).toISOString(),
  };
}

class MemoryStore implements RefreshTokenStore {
  constructor(public value: string | null = null) {}
  async load() {
    return this.value;
  }
  async save(value: string) {
    this.value = value;
  }
  async clear() {
    this.value = null;
  }
}

function json(status: number, body?: unknown): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), { status });
}

const pause = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

type Handler = (path: string, init: RequestInit, authorization: string | null) => Promise<Response>;

/** 가짜 서버. 재발급 요청 수를 센다. */
function setUp(handler: Handler, store = new MemoryStore('r1')) {
  const calls = { refresh: 0, unauthorized: 0 };
  const onSessionExpired = jest.fn();
  configureApiClient({
    baseUrl: 'https://api.test/',
    tokenStore: store,
    onSessionExpired,
    now: () => NOW,
    fetch: async (input, init = {}) => {
      const path = String(input).replace('https://api.test', '');
      if (path === '/auth/token/refresh') {
        calls.refresh += 1;
      }
      const response = await handler(path, init, new Headers(init.headers).get('Authorization'));
      if (response.status === 401) {
        calls.unauthorized += 1;
      }
      return response;
    },
  });
  return { calls, store, onSessionExpired };
}

/** 'new' 토큰만 받는 보호된 API와, 'r1'을 받으면 새 토큰을 주는 재발급 API */
const server: Handler = async (path, _init, authorization) => {
  if (path === '/auth/token/refresh') {
    await pause(10);
    return json(200, tokens('new', 'r2'));
  }
  return authorization === 'Bearer new' ? json(200, { ok: true }) : json(401, { status: 401, code: 'UNAUTHORIZED' });
};

const get = (path: string) => apiFetch<{ status: number; data: unknown }>(path, { method: 'GET' });

describe('공통 HTTP 계층', () => {
  test('A-45 여러 요청이 동시에 401을 받아도 재발급 요청은 한 번만 보낸다', async () => {
    const { calls, store } = setUp(server);
    await startSession(tokens('old', 'r1'));

    const results = await Promise.all([1, 2, 3, 4, 5].map(() => get('/me')));

    expect(results.map((result) => result.status)).toEqual([200, 200, 200, 200, 200]);
    expect(calls.refresh).toBe(1);
    expect(store.value).toBe('r2');
  });

  test('재발급이 끝난 뒤에 도착한 401은 다시 재발급하지 않고 새 토큰으로 다시 보낸다', async () => {
    let lateResponse: () => void = () => {};
    const late = new Promise<void>((resolve) => {
      lateResponse = resolve;
    });
    const { calls } = setUp(async (path, init, authorization) => {
      if (path === '/late' && authorization === 'Bearer old') {
        await late;
      }
      return server(path, init, authorization);
    });
    await startSession(tokens('old', 'r1'));

    const slow = get('/late');
    expect((await get('/me')).status).toBe(200);
    lateResponse();

    expect((await slow).status).toBe(200);
    expect(calls.refresh).toBe(1);
  });

  test('access token이 만료됐으면 401을 받기 전에 먼저 재발급한다', async () => {
    const { calls } = setUp(server);
    await startSession(tokens('old', 'r1', -MINUTE));

    expect((await get('/me')).status).toBe(200);
    expect(calls.refresh).toBe(1);
    expect(calls.unauthorized).toBe(0);
  });

  test('로그인하지 않았으면 토큰 없이 보내고 재발급하지 않는다', async () => {
    const { calls } = setUp(server, new MemoryStore(null));

    expect((await get('/me')).status).toBe(401);
    expect(calls.refresh).toBe(0);
  });

  test('인증 없이 쓰는 /auth/ 요청에는 토큰을 붙이지 않는다', async () => {
    const seen: (string | null)[] = [];
    setUp(async (_path, _init, authorization) => {
      seen.push(authorization);
      return json(200, {});
    });
    await startSession(tokens('old', 'r1'));

    await apiFetch('/auth/logout', { method: 'POST', body: '{}' });

    expect(seen).toEqual([null]);
  });

  test('서버가 refresh token을 거부하면 토큰을 지우고 세션이 끝났다고 한 번 알린다', async () => {
    const { store, onSessionExpired } = setUp(async (path) =>
      path === '/auth/token/refresh'
        ? json(401, { status: 401, code: 'REFRESH_TOKEN_INVALID' })
        : json(401, { status: 401, code: 'UNAUTHORIZED' }),
    );
    await startSession(tokens('old', 'r1'));

    const results = await Promise.all([get('/me'), get('/families/1')]);

    expect(results.map((result) => result.status)).toEqual([401, 401]);
    expect(store.value).toBeNull();
    expect(onSessionExpired).toHaveBeenCalledTimes(1);
  });

  test('연결이 끊겨 재발급하지 못하면 토큰을 지우지 않고 연결 오류를 낸다', async () => {
    const { store, onSessionExpired } = setUp(async (path, init, authorization) => {
      if (path === '/auth/token/refresh') {
        throw new TypeError('Network request failed');
      }
      return server(path, init, authorization);
    });
    await startSession(tokens('old', 'r1'));

    await expect(get('/me')).rejects.toBeInstanceOf(NetworkError);
    expect(store.value).toBe('r1');
    expect(onSessionExpired).not.toHaveBeenCalled();
  });

  test('서버 오류로 재발급하지 못해도 토큰을 지우지 않는다', async () => {
    const { store } = setUp(async (path, init, authorization) =>
      path === '/auth/token/refresh' ? json(503) : server(path, init, authorization),
    );
    await startSession(tokens('old', 'r1'));

    await expect(get('/me')).rejects.toBeInstanceOf(ApiError);
    expect(store.value).toBe('r1');
  });

  test('재발급하는 사이에 로그아웃하면 받은 토큰을 저장하지 않는다', async () => {
    const { store } = setUp(server);
    await startSession(tokens('old', 'r1', -MINUTE));

    const pending = get('/me');
    await endSession();
    await pending;

    expect(store.value).toBeNull();
  });

  test('JSON이 아닌 오류 본문은 버리고 상태 코드만 돌려준다', async () => {
    setUp(async () => new Response('<html>Bad Gateway</html>', { status: 502 }));
    await startSession(tokens('old', 'r1'));

    const result = await get('/me');

    expect(result).toMatchObject({ status: 502, data: undefined });
  });

  test('실패 응답의 Retry-After(초)를 ApiError에 담는다. 초가 아닌 값은 버린다', async () => {
    setUp(async () => {
      const response = json(429, { status: 429, code: 'LOGIN_LOCKED' });
      response.headers.set('Retry-After', '30');
      return response;
    });

    const error = await ok(apiFetch<{ status: number; data: unknown; headers: Headers }>('/auth/login', { method: 'POST' })).catch(
      (caught: unknown) => caught,
    );

    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({ status: 429, code: 'LOGIN_LOCKED', retryAfterSeconds: 30 });
    expect(new ApiError(429, undefined, new Headers({ 'Retry-After': 'Wed, 21 Oct 2026 07:28:00 GMT' })).retryAfterSeconds).toBeUndefined();
  });
});
