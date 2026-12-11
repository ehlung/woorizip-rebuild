import AsyncStorage from '@react-native-async-storage/async-storage';
import { onlineManager, type QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { RefreshTokenStore, TokenResponse } from '@woorizip/api-client';
import { act, fireEvent, renderRouter, screen, waitFor } from 'expo-router/testing-library';
import { AccessibilityInfo } from 'react-native';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import SignedInLayout from '../../../app/(app)/_layout';
import HomeScreen from '../../../app/(app)/index';
import LoginScreen from '../../../app/login';
import WelcomeScreen from '../../../app/welcome';
import { ToastProvider } from '../../components';
import { createQueryClient } from '../../data/query-client';
import { REMEMBERED_EMAIL_KEY } from '../../data/remembered-email';
import { SessionProvider } from '../../data/session';
import { createTestQueryClient } from '../../test-utils';
import { SCREEN_SIZE_STORAGE_KEY, ScreenSizeProvider } from '../../theme/ScreenSizeProvider';
import { RootNavigator } from '../RootNavigator';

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

const EMAIL = 'mom@example.com';
const PASSWORD = 'right-password';

const tokens: TokenResponse = {
  userId: 1,
  accessToken: 'access',
  accessTokenExpiresAt: '2100-01-01T00:00:00Z',
  refreshToken: 'r1',
  refreshTokenExpiresAt: '2100-01-01T00:00:00Z',
};

type Reply = { status: number; body?: unknown; headers?: Record<string, string> };

/** 서버 대신 답하는 fetch. 계정은 하나(곰돌이, 화면 크기 크게)이고, locked@example.com은 잠겨 있다. */
function fakeServer(override?: (path: string) => Reply | undefined) {
  const requests: { path: string; body: unknown }[] = [];
  const original = globalThis.fetch;
  globalThis.fetch = jest.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const path = String(input).replace('https://api.test', '');
    const body = typeof init?.body === 'string' ? JSON.parse(init.body) : undefined;
    requests.push({ path, body });
    const reply = override?.(path) ?? defaultReply(path, body);
    return new Response(reply.body === undefined ? null : JSON.stringify(reply.body), {
      status: reply.status,
      headers: reply.headers,
    });
  }) as typeof fetch;
  return { requests, restore: () => (globalThis.fetch = original) };
}

function defaultReply(path: string, body: { email?: string; password?: string } | undefined): Reply {
  switch (path) {
    case '/auth/login':
      if (body?.email === 'locked@example.com') {
        return { status: 429, body: { status: 429, code: 'LOGIN_LOCKED' }, headers: { 'Retry-After': '30' } };
      }
      return body?.email === EMAIL && body.password === PASSWORD
        ? { status: 200, body: tokens }
        : { status: 401, body: { status: 401, code: 'LOGIN_FAILED' } };
    case '/auth/token/refresh':
      return { status: 200, body: tokens };
    case '/me':
      return { status: 200, body: { userId: 1, nickname: '곰돌이', screenSize: 'LARGE', family: null } };
    case '/auth/logout':
      return { status: 204 };
    default:
      return { status: 404, body: { status: 404, code: 'NOT_FOUND' } };
  }
}

/**
 * 앱과 같은 공급자와 RootNavigator로 실제 화면 파일을 그린다. 서버 주소와 토큰 저장소만 테스트용이다. QueryClient는
 * 기본으로 다시 시도하지 않는 테스트용이고, 앱의 다시 시도 설정을 볼 때는 앱의 것을 넘긴다.
 */
async function renderApp(store: MemoryStore, client: QueryClient = createTestQueryClient()) {
  function TestRootLayout() {
    return (
      <SafeAreaProvider
        initialMetrics={{ frame: { x: 0, y: 0, width: 390, height: 844 }, insets: { top: 0, left: 0, right: 0, bottom: 0 } }}
      >
        <ScreenSizeProvider>
          <ToastProvider>
            <QueryClientProvider client={client}>
              <SessionProvider baseUrl="https://api.test" tokenStore={store}>
                <RootNavigator />
              </SessionProvider>
            </QueryClientProvider>
          </ToastProvider>
        </ScreenSizeProvider>
      </SafeAreaProvider>
    );
  }
  return renderRouter({
    _layout: TestRootLayout,
    welcome: WelcomeScreen,
    login: LoginScreen,
    '(app)/_layout': SignedInLayout,
    '(app)/index': HomeScreen,
  });
}

async function fillAndSubmit(email: string, password: string) {
  await fireEvent.changeText(screen.getByTestId('login-email'), email);
  await fireEvent.changeText(screen.getByTestId('login-password'), password);
  await fireEvent.press(screen.getByTestId('login-submit'));
}

/** renderRouter는 가짜 시계를 켠다. 시간을 보내며 그동안 생긴 화면 변화를 반영한다. */
async function tick(ms: number) {
  await act(async () => {
    await jest.advanceTimersByTimeAsync(ms);
  });
}

const REFRESH_REJECTED: Reply = { status: 401, body: { status: 401, code: 'REFRESH_TOKEN_INVALID' } };

describe('로그인 상태에 따른 화면', () => {
  let server: ReturnType<typeof fakeServer>;

  beforeEach(async () => {
    await AsyncStorage.clear();
    server = fakeServer();
  });

  afterEach(() => {
    server.restore();
  });

  test('로그아웃 상태로 켜면 시작 화면이 보이고, 시작하기를 누르면 로그인 화면으로 간다', async () => {
    const app = await renderApp(new MemoryStore(null));

    expect(await screen.findByText('시작하기')).toBeOnTheScreen();
    expect(app.getPathname()).toBe('/welcome');

    await fireEvent.press(screen.getByText('시작하기'));

    expect(await screen.findByTestId('login-email')).toBeOnTheScreen();
    expect(app.getPathname()).toBe('/login');
  });

  test('로그인하면 홈으로 가고, 계정의 화면 크기 단계가 적용되어 기기에 저장되며, 이메일을 기억한다', async () => {
    const store = new MemoryStore(null);
    const app = await renderApp(store);
    await fireEvent.press(await screen.findByText('시작하기'));

    await fillAndSubmit(` ${EMAIL} `, PASSWORD);

    expect(await screen.findByText('곰돌이님, 반가워요.')).toBeOnTheScreen();
    expect(screen.getByText('화면 크기: 크게')).toBeOnTheScreen();
    expect(app.getPathname()).toBe('/');
    expect(store.value).toBe('r1');
    expect(server.requests.find((request) => request.path === '/auth/login')?.body).toEqual({
      email: EMAIL,
      password: PASSWORD,
    });
    expect(await AsyncStorage.getItem(SCREEN_SIZE_STORAGE_KEY)).toBe('large');
    expect(await AsyncStorage.getItem(REMEMBERED_EMAIL_KEY)).toBe(EMAIL);
  });

  test('저장된 refresh token이 있으면 홈으로 시작하고, 로그아웃하면 시작 화면으로 돌아간다', async () => {
    const store = new MemoryStore('r1');
    const app = await renderApp(store);

    expect(await screen.findByText('곰돌이님, 반가워요.')).toBeOnTheScreen();
    expect(app.getPathname()).toBe('/');

    await fireEvent.press(screen.getByText('로그아웃'));

    expect(await screen.findByText('시작하기')).toBeOnTheScreen();
    expect(store.value).toBeNull();
    expect(server.requests.map((request) => request.path)).toContain('/auth/logout');
  });

  test('저장된 refresh token을 서버가 거부하면 로그인 화면으로 가고 다시 로그인하라고 알린다(ADR 0009)', async () => {
    server.restore();
    server = fakeServer((path) => (path === '/auth/token/refresh' ? REFRESH_REJECTED : undefined));
    const store = new MemoryStore('expired');
    const app = await renderApp(store);

    expect(await screen.findByTestId('login-email')).toBeOnTheScreen();
    expect(app.getPathname()).toBe('/login');
    expect(screen.getByText('로그인이 끝났어요. 다시 로그인해 주세요.')).toBeOnTheScreen();
    expect(store.value).toBeNull();
    await tick(300);
    // 재발급을 한 번 거부당한 뒤 요청이 이어지지 않는다.
    expect(server.requests.filter((request) => request.path === '/auth/token/refresh')).toHaveLength(1);
  });

  test('세션이 끝난 뒤 다시 로그인했다가 로그아웃하면 시작 화면으로 간다', async () => {
    server.restore();
    let refreshed = false;
    server = fakeServer((path) => {
      if (path === '/auth/token/refresh' && !refreshed) {
        refreshed = true;
        return REFRESH_REJECTED;
      }
      return undefined;
    });
    const app = await renderApp(new MemoryStore('expired'));
    await screen.findByTestId('login-email');

    await fillAndSubmit(EMAIL, PASSWORD);
    expect(await screen.findByText('곰돌이님, 반가워요.')).toBeOnTheScreen();
    await fireEvent.press(screen.getByText('로그아웃'));

    expect(await screen.findByText('시작하기')).toBeOnTheScreen();
    expect(app.getPathname()).toBe('/welcome');
  });

  test('로그인 한 번에 계정은 한 번만 불러온다. 홈은 세션이 불러온 계정을 다시 쓴다', async () => {
    await renderApp(new MemoryStore(null));
    await fireEvent.press(await screen.findByText('시작하기'));

    await fillAndSubmit(EMAIL, PASSWORD);
    expect(await screen.findByText('곰돌이님, 반가워요.')).toBeOnTheScreen();
    await tick(300);

    expect(server.requests.map((request) => request.path)).toEqual(['/auth/login', '/me']);
  });

  test('로그인하는 사이에 서버가 세션을 끝내면 로그인 상태로 바꾸지 않는다', async () => {
    server.restore();
    server = fakeServer((path) => {
      if (path === '/me') {
        return { status: 401, body: { status: 401, code: 'UNAUTHORIZED' } };
      }
      return path === '/auth/token/refresh' ? REFRESH_REJECTED : undefined;
    });
    const store = new MemoryStore(null);
    const app = await renderApp(store);
    await fireEvent.press(await screen.findByText('시작하기'));

    await fillAndSubmit(EMAIL, PASSWORD);
    await tick(500);

    expect(app.getPathname()).toBe('/login');
    expect(screen.getByTestId('login-email')).toBeOnTheScreen();
    expect(screen.queryByText('로그아웃')).toBeNull();
    expect(screen.getByText('로그인이 끝났어요. 다시 로그인해 주세요.')).toBeOnTheScreen();
    expect(store.value).toBeNull();
    expect(screen.getByTestId('login-submit').props.accessibilityState).toEqual({ disabled: false, busy: false });
  });

  test('로그아웃한 뒤 로그인 화면을 열면 기억한 이메일이 채워져 있다', async () => {
    await AsyncStorage.setItem(REMEMBERED_EMAIL_KEY, EMAIL);
    await renderApp(new MemoryStore(null));

    await fireEvent.press(await screen.findByText('시작하기'));

    await waitFor(() => expect(screen.getByTestId('login-email').props.value).toBe(EMAIL));
    expect(screen.getByTestId('login-password').props.value).toBe('');
  });
});

describe('로그인 화면의 오류', () => {
  let server: ReturnType<typeof fakeServer>;

  beforeEach(async () => {
    await AsyncStorage.clear();
  });

  afterEach(() => {
    server.restore();
    onlineManager.setOnline(true);
    jest.restoreAllMocks();
  });

  async function openLogin(client?: QueryClient) {
    await renderApp(new MemoryStore(null), client);
    await fireEvent.press(await screen.findByText('시작하기'));
    await screen.findByTestId('login-email');
  }

  test('빈 칸이면 서버에 보내지 않고 칸 아래에 안내한다', async () => {
    server = fakeServer();
    await openLogin();

    await fireEvent.press(screen.getByTestId('login-submit'));

    expect(screen.getByText('이메일을 적어 주세요.')).toBeOnTheScreen();
    expect(screen.getByText('비밀번호를 적어 주세요.')).toBeOnTheScreen();
    expect(server.requests).toHaveLength(0);
  });

  test('이메일이나 비밀번호가 틀리면 어느 쪽인지 밝히지 않고 같은 문구를 보여 준다(A-47)', async () => {
    server = fakeServer();
    await openLogin();

    await fillAndSubmit(EMAIL, 'wrong-password');

    expect(await screen.findByText('이메일 또는 비밀번호가 맞지 않아요.')).toBeOnTheScreen();
    expect(await AsyncStorage.getItem(REMEMBERED_EMAIL_KEY)).toBeNull();
  });

  test('로그인에 실패하면 화면 읽기 프로그램에 오류 문구를 읽어 달라고 요청한다', async () => {
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibility');
    server = fakeServer();
    await openLogin();

    await fillAndSubmit(EMAIL, 'wrong-password');

    expect(await screen.findByTestId('login-error')).toBeOnTheScreen();
    expect(announce).toHaveBeenCalledWith('이메일 또는 비밀번호가 맞지 않아요.');
    expect(screen.getByTestId('login-error').props.accessibilityLiveRegion).toBe('polite');
  });

  test('잠겨 있으면 서버가 준 남은 시간을 보여 준다', async () => {
    server = fakeServer();
    await openLogin();

    await fillAndSubmit('locked@example.com', PASSWORD);

    expect(await screen.findByText('로그인에 여러 번 실패했어요. 30초 뒤에 다시 해 주세요.')).toBeOnTheScreen();
  });

  test('서버에 닿지 못하면 연결을 확인하라고 안내하고 로그인 화면에 남는다', async () => {
    server = fakeServer();
    globalThis.fetch = jest.fn(async () => {
      throw new TypeError('Network request failed');
    }) as typeof fetch;
    await openLogin();

    await fillAndSubmit(EMAIL, PASSWORD);

    expect(await screen.findByText('인터넷 연결을 확인하고 다시 시도해 주세요.')).toBeOnTheScreen();
    expect(screen.getByTestId('login-email')).toBeOnTheScreen();
  });

  test('기기가 오프라인이어도 연결을 기다리며 멈추지 않고, 연결 안내를 보여 준 뒤 다시 누를 수 있다', async () => {
    server = fakeServer();
    let attempts = 0;
    await openLogin();
    onlineManager.setOnline(false);
    globalThis.fetch = jest.fn(async () => {
      attempts += 1;
      throw new TypeError('Network request failed');
    }) as typeof fetch;

    await fillAndSubmit(EMAIL, PASSWORD);
    await tick(500);

    expect(attempts).toBe(1);
    expect(screen.getByText('인터넷 연결을 확인하고 다시 시도해 주세요.')).toBeOnTheScreen();
    expect(screen.getByTestId('login-submit').props.accessibilityState).toEqual({ disabled: false, busy: false });
  });

  test('기기가 오프라인으로 보여도 요청이 닿으면 계정을 기다리며 멈추지 않고 로그인을 마친다', async () => {
    server = fakeServer();
    await openLogin();
    onlineManager.setOnline(false);

    await fillAndSubmit(EMAIL, PASSWORD);

    expect(await screen.findByText('곰돌이님, 반가워요.')).toBeOnTheScreen();
    expect(screen.getByText('화면 크기: 크게')).toBeOnTheScreen();
  });

  test('요청 중에 키보드의 이동 키를 다시 눌러도 로그인을 한 번만 보낸다', async () => {
    server = fakeServer();
    const answer = globalThis.fetch;
    let loginCalls = 0;
    let release: () => void = () => {};
    globalThis.fetch = jest.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      if (String(input).endsWith('/auth/login')) {
        loginCalls += 1;
        await new Promise<void>((resolve) => {
          release = resolve;
        });
      }
      return answer(input, init);
    }) as typeof fetch;
    await openLogin();

    await fireEvent.changeText(screen.getByTestId('login-email'), EMAIL);
    await fireEvent.changeText(screen.getByTestId('login-password'), PASSWORD);
    await fireEvent(screen.getByTestId('login-password'), 'submitEditing');
    await fireEvent(screen.getByTestId('login-password'), 'submitEditing');
    await tick(50);

    expect(loginCalls).toBe(1);
    release();
    expect(await screen.findByText('곰돌이님, 반가워요.')).toBeOnTheScreen();
  });

  test('로그인 뒤 계정을 불러오지 못해도 홈으로 가고, 기기의 화면 크기 단계를 그대로 쓴다', async () => {
    let meCalls = 0;
    server = fakeServer((path) => {
      if (path === '/me' && meCalls++ === 0) {
        return { status: 503, body: { status: 503, code: 'INTERNAL_ERROR' } };
      }
      return undefined;
    });
    await openLogin();

    await fillAndSubmit(EMAIL, PASSWORD);

    expect(await screen.findByText('곰돌이님, 반가워요.')).toBeOnTheScreen();
    expect(screen.getByText('화면 크기: 보통')).toBeOnTheScreen();
    expect(await AsyncStorage.getItem(SCREEN_SIZE_STORAGE_KEY)).toBeNull();
  });

  test('앱의 QueryClient에서도 로그인 뒤 계정을 불러오지 못하면 다시 시도하지 않고 바로 홈으로 간다', async () => {
    server = fakeServer((path) => (path === '/me' ? { status: 503, body: { status: 503, code: 'INTERNAL_ERROR' } } : undefined));
    const client = createQueryClient();
    await openLogin(client);

    await fillAndSubmit(EMAIL, PASSWORD);
    let waited = 0;
    while (screen.queryByTestId('login-email') !== null && waited < 5000) {
      await tick(100);
      waited += 100;
    }

    // 앱의 기본 설정(서버 오류는 두 번 더, 1초와 2초 뒤)대로 다시 시도하면 3초가 걸린다.
    expect(waited).toBeLessThanOrEqual(100);
    client.clear();
  });
});
