// 생성된 요청 함수(src/generated)가 모두 이 함수로 요청을 보낸다. 공통 HTTP 계층이다(03-architecture 8장, 10장).
//
// - 서버 주소는 코드에 쓰지 않고 앱이 시작할 때 설정한다 (ADR 0006, ADR 0014).
// - access token은 메모리에, refresh token은 앱이 넘겨준 저장소(앱은 SecureStore)에 둔다 (ADR 0009).
// - access token이 없거나 곧 만료되면 먼저 재발급하고, 401을 받으면 재발급을 한 번만 한 뒤 원래 요청을 한 번 더 보낸다.
//   여러 요청이 동시에 재발급을 원해도 재발급 요청은 하나만 보내고 나머지는 그 결과를 기다린다 (A-45).
import type { TokenResponse } from './generated/api';
import { ApiError, NetworkError } from './result';

/** refresh token을 두는 곳. 앱은 SecureStore로 만든다. */
export interface RefreshTokenStore {
  load(): Promise<string | null>;
  save(refreshToken: string): Promise<void>;
  clear(): Promise<void>;
}

export type ApiClientOptions = {
  baseUrl: string;
  /** 없으면 토큰을 붙이지 않고 재발급도 하지 않는다. */
  tokenStore?: RefreshTokenStore;
  /** 서버가 refresh token을 거부해 토큰을 지웠을 때 부른다. 앱은 로그인 화면으로 보낸다. */
  onSessionExpired?: () => void;
  /** 테스트에서 바꾼다. */
  fetch?: typeof fetch;
  now?: () => number;
};

/**
 * 인증 없이 쓰는 API. 명세에서 인증을 요구하지 않는 API는 모두 이 경로 아래에 있다(로그인, 로그아웃, 토큰 재발급, 가입,
 * 비밀번호 재설정). 여기에는 토큰을 붙이지 않고 401에도 재발급하지 않는다. 명세와 어긋나면 테스트가 실패한다.
 */
export const PUBLIC_PATH_PREFIX = '/auth/';
const REFRESH_PATH = '/auth/token/refresh';

/** 만료 시각보다 이만큼 먼저 재발급한다. 요청이 가는 동안 만료되는 것을 피한다. */
const EXPIRY_MARGIN_MS = 30_000;

type AccessToken = { value: string; expiresAt: number };
type RawResponse = { status: number; data: unknown; headers: Headers };

let options: ApiClientOptions | undefined;
let baseUrl = '';
let accessToken: AccessToken | null = null;
let refreshing: Promise<string | null> | null = null;
/** 세션을 시작하거나 끝낼 때마다 바뀐다. 그 사이에 끝난 재발급 결과는 버린다. */
let sessionVersion = 0;

export function configureApiClient(next: ApiClientOptions): void {
  options = next;
  baseUrl = next.baseUrl.replace(/\/+$/, '');
  accessToken = null;
  refreshing = null;
  sessionVersion += 1;
}

/** 로그인이나 가입으로 받은 토큰을 저장한다. */
export async function startSession(tokens: TokenResponse): Promise<void> {
  const store = requireOptions().tokenStore;
  sessionVersion += 1;
  accessToken = toAccessToken(tokens);
  await store?.save(tokens.refreshToken);
}

/** 토큰을 지운다. 서버의 로그아웃 요청은 부르는 쪽이 먼저 보낸다. */
export async function endSession(): Promise<void> {
  const store = requireOptions().tokenStore;
  sessionVersion += 1;
  accessToken = null;
  refreshing = null;
  await store?.clear();
}

export async function apiFetch<T>(url: string, init: RequestInit): Promise<T> {
  const current = requireOptions();
  if (url.startsWith(PUBLIC_PATH_PREFIX) || current.tokenStore === undefined) {
    return (await send(url, init, null)) as T;
  }
  const token = await validAccessToken();
  const response = await send(url, init, token);
  if (response.status !== 401) {
    return response as T;
  }
  const renewed = await renewAfterUnauthorized(token);
  return (renewed === null ? response : await send(url, init, renewed)) as T;
}

function requireOptions(): ApiClientOptions {
  if (options === undefined) {
    throw new Error('API 서버 주소가 없습니다. 앱이 시작할 때 configureApiClient를 먼저 호출하세요.');
  }
  return options;
}

function now(): number {
  return (options?.now ?? Date.now)();
}

function toAccessToken(tokens: TokenResponse): AccessToken {
  return { value: tokens.accessToken, expiresAt: Date.parse(tokens.accessTokenExpiresAt) };
}

/** 지금 쓸 수 있는 access token. 없거나 곧 만료되면 재발급한다. 로그인하지 않았으면 null이다. */
async function validAccessToken(): Promise<string | null> {
  if (refreshing !== null) {
    return refreshing;
  }
  if (accessToken !== null && accessToken.expiresAt - now() > EXPIRY_MARGIN_MS) {
    return accessToken.value;
  }
  return refresh();
}

/** 401을 받은 뒤. 그사이 다른 요청이 이미 새 토큰을 받았으면 그것을 쓰고, 아니면 재발급한다. */
async function renewAfterUnauthorized(used: string | null): Promise<string | null> {
  if (refreshing !== null) {
    return refreshing;
  }
  if (accessToken !== null && accessToken.value !== used) {
    return accessToken.value;
  }
  return refresh();
}

/** 재발급은 한 번에 하나만 한다. 진행 중이면 그 결과를 같이 기다린다. */
function refresh(): Promise<string | null> {
  if (refreshing === null) {
    refreshing = requestNewTokens().finally(() => {
      refreshing = null;
    });
  }
  return refreshing;
}

async function requestNewTokens(): Promise<string | null> {
  const store = requireOptions().tokenStore;
  const version = sessionVersion;
  const refreshToken = await store?.load();
  if (store === undefined || refreshToken === null || refreshToken === undefined) {
    return null;
  }
  const response = await send(
    REFRESH_PATH,
    { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ refreshToken }) },
    null,
  );
  if (version !== sessionVersion) {
    // 재발급하는 사이에 로그아웃하거나 다시 로그인했다. 이 결과는 쓰지 않는다.
    return accessToken?.value ?? null;
  }
  if (response.status === 200) {
    const tokens = response.data as TokenResponse;
    accessToken = toAccessToken(tokens);
    await store.save(tokens.refreshToken);
    return accessToken.value;
  }
  if (response.status === 400 || response.status === 401) {
    // 서버가 refresh token을 거부했다(만료, 로그아웃, 재사용 감지). 다시 로그인해야 한다.
    accessToken = null;
    await store.clear();
    options?.onSessionExpired?.();
    return null;
  }
  // 서버 오류나 요청 제한은 토큰을 지우지 않는다. 잠깐의 문제로 로그아웃되지 않게 한다(ADR 0009 판단 기준 3).
  throw new ApiError(response.status, response.data, response.headers);
}

async function send(url: string, init: RequestInit, token: string | null): Promise<RawResponse> {
  const headers = new Headers(init.headers);
  if (token !== null) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  let response: Response;
  try {
    response = await (options?.fetch ?? fetch)(`${baseUrl}${url}`, { ...init, headers });
  } catch (cause) {
    throw new NetworkError(cause);
  }
  const text = await response.text();
  // 오류 응답도 본문(ApiProblem)을 그대로 돌려준다. 앱은 status와 data.code로 처리 방식을 정한다.
  return { data: parseBody(text), status: response.status, headers: response.headers };
}

function parseBody(text: string): unknown {
  if (text.length === 0) {
    return undefined;
  }
  try {
    return JSON.parse(text);
  } catch {
    // 프록시의 HTML 오류 페이지처럼 JSON이 아닌 본문은 버린다. 상태 코드로 처리한다.
    return undefined;
  }
}
