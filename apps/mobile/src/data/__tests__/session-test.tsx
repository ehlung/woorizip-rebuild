import { apiFetch, type RefreshTokenStore, type TokenResponse } from '@woorizip/api-client';
import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { AppText, Button } from '../../components';
import { renderWithQuery } from '../../test-utils';
import { SessionProvider, useSession } from '../session';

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

const tokens: TokenResponse = {
  userId: 1,
  accessToken: 'access',
  accessTokenExpiresAt: '2000-01-01T00:00:00Z',
  refreshToken: 'r1',
  refreshTokenExpiresAt: '2100-01-01T00:00:00Z',
};

function Harness() {
  const session = useSession();
  return (
    <>
      <AppText testID="status">{session.status}</AppText>
      <Button label="로그인" onPress={() => void session.signIn(tokens)} />
      <Button label="로그아웃" onPress={() => void session.signOut()} />
    </>
  );
}

type Reply = { status: number; body?: unknown };

/** 서버 대신 답하는 fetch. 받은 요청 경로를 모은다. */
function fakeServer(reply: (path: string) => Reply) {
  const paths: string[] = [];
  const original = globalThis.fetch;
  globalThis.fetch = jest.fn(async (input: RequestInfo | URL) => {
    const path = String(input).replace('https://api.test', '');
    paths.push(path);
    const { status, body } = reply(path);
    return new Response(body === undefined ? null : JSON.stringify(body), { status });
  }) as typeof fetch;
  return { paths, restore: () => (globalThis.fetch = original) };
}

async function renderSession(store: MemoryStore) {
  const result = await renderWithQuery(
    <SessionProvider baseUrl="https://api.test" tokenStore={store}>
      <Harness />
    </SessionProvider>,
  );
  return result;
}

const statusText = () => screen.getByTestId('status').props.children;

describe('로그인 상태', () => {
  test('저장된 refresh token이 있으면 로그인 상태로, 없으면 로그아웃 상태로 시작한다', async () => {
    const first = await renderSession(new MemoryStore('r1'));
    await waitFor(() => expect(statusText()).toBe('signedIn'));
    await first.unmount();

    await renderSession(new MemoryStore(null));
    await waitFor(() => expect(statusText()).toBe('signedOut'));
  });

  test('로그인하면 refresh token만 기기에 저장한다', async () => {
    const store = new MemoryStore(null);
    await renderSession(store);
    await waitFor(() => expect(statusText()).toBe('signedOut'));

    await fireEvent.press(screen.getByText('로그인'));

    await waitFor(() => expect(statusText()).toBe('signedIn'));
    expect(store.value).toBe('r1');
  });

  test('로그아웃하면 서버에 알리고 토큰과 불러온 데이터를 지운다', async () => {
    const server = fakeServer(() => ({ status: 204 }));
    try {
      const store = new MemoryStore('r1');
      const { client } = await renderSession(store);
      await waitFor(() => expect(statusText()).toBe('signedIn'));
      client.setQueryData(['me'], { nickname: '곰돌이' });

      await fireEvent.press(screen.getByText('로그아웃'));

      await waitFor(() => expect(statusText()).toBe('signedOut'));
      expect(server.paths).toEqual(['/auth/logout']);
      expect(store.value).toBeNull();
      expect(client.getQueryData(['me'])).toBeUndefined();
    } finally {
      server.restore();
    }
  });

  test('서버가 refresh token을 거부하면 로그아웃 상태가 되고 불러온 데이터를 지운다', async () => {
    const server = fakeServer((path) =>
      path === '/auth/token/refresh'
        ? { status: 401, body: { status: 401, code: 'REFRESH_TOKEN_INVALID' } }
        : { status: 401, body: { status: 401, code: 'UNAUTHORIZED' } },
    );
    try {
      const store = new MemoryStore('r1');
      const { client } = await renderSession(store);
      await waitFor(() => expect(statusText()).toBe('signedIn'));
      client.setQueryData(['me'], { nickname: '곰돌이' });

      await act(async () => {
        await apiFetch('/me', { method: 'GET' });
      });

      expect(statusText()).toBe('signedOut');
      expect(store.value).toBeNull();
      expect(client.getQueryData(['me'])).toBeUndefined();
      expect(screen.getByText('로그인이 끝났어요. 다시 로그인해 주세요.')).toBeOnTheScreen();
    } finally {
      server.restore();
    }
  });
});
