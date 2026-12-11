import AsyncStorage from '@react-native-async-storage/async-storage';
import { QueryClientProvider } from '@tanstack/react-query';
import type { RefreshTokenStore, TokenResponse } from '@woorizip/api-client';
import { fireEvent, renderRouter, screen, waitFor } from 'expo-router/testing-library';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import SignedInLayout from '../../../app/(app)/_layout';
import HomeScreen from '../../../app/(app)/index';
import LoginScreen from '../../../app/login';
import WelcomeScreen from '../../../app/welcome';
import { ToastProvider } from '../../components';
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

/** 앱과 같은 공급자와 RootNavigator로 실제 화면 파일을 그린다. 서버 주소와 토큰 저장소만 테스트용이다. */
async function renderApp(store: MemoryStore) {
  const client = createTestQueryClient();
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
  });

  async function openLogin() {
    await renderApp(new MemoryStore(null));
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
    expect(screen.getByTestId('login-error').props.accessibilityRole).toBe('alert');
    expect(await AsyncStorage.getItem(REMEMBERED_EMAIL_KEY)).toBeNull();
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
});
