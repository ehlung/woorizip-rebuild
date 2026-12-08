import { useQueryClient } from '@tanstack/react-query';
import {
  configureApiClient,
  endSession,
  logout,
  startSession,
  type RefreshTokenStore,
  type TokenResponse,
} from '@woorizip/api-client';
import { createContext, type ReactNode, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { useToast } from '../components';
import { secureTokenStore } from './token-store';

/** 로그인 상태. loading은 저장소에서 refresh token을 읽는 중이다. */
export type SessionStatus = 'loading' | 'signedIn' | 'signedOut';

type SessionState = {
  status: SessionStatus;
  /** 로그인이나 가입으로 받은 토큰을 저장한다(로그인 화면은 PR 3). */
  signIn: (tokens: TokenResponse) => Promise<void>;
  /** 서버에 로그아웃을 알리고 기기의 토큰을 지운다. */
  signOut: () => Promise<void>;
};

const SessionContext = createContext<SessionState | null>(null);

/**
 * 서버 주소. Expo는 process.env.EXPO_PUBLIC_*를 점 표기로 쓴 곳만 번들에 넣는다(Expo 문서 "Environment variables in
 * Expo"). 값은 apps/mobile/.env에 둔다(.env.example 참고). 코드에 주소를 쓰지 않는다(A-29).
 */
export function apiBaseUrl(): string | undefined {
  return process.env.EXPO_PUBLIC_API_URL;
}

/**
 * 공통 HTTP 계층을 설정하고 로그인 상태를 앱 전체에 준다. 공통 HTTP 계층이 refresh token을 거부당해 세션을 끝내면, 불러온
 * 데이터를 지우고 로그아웃 상태로 바꾼다.
 */
export function SessionProvider({
  children,
  baseUrl = apiBaseUrl(),
  tokenStore = secureTokenStore,
}: {
  children: ReactNode;
  baseUrl?: string;
  tokenStore?: RefreshTokenStore;
}) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const configured = baseUrl !== undefined && baseUrl.length > 0;
  // 서버 주소가 없으면 요청을 보낼 수 없으므로 로그아웃 상태로 시작한다.
  const [status, setStatus] = useState<SessionStatus>(configured ? 'loading' : 'signedOut');

  useEffect(() => {
    if (!configured) {
      console.warn('EXPO_PUBLIC_API_URL이 없습니다. apps/mobile/.env.example을 보고 .env를 만드세요.');
      return;
    }
    configureApiClient({
      baseUrl,
      tokenStore,
      onSessionExpired: () => {
        queryClient.clear();
        setStatus('signedOut');
        toast.show('로그인이 끝났어요. 다시 로그인해 주세요.');
      },
    });
    let active = true;
    tokenStore
      .load()
      .then((token) => active && setStatus(token === null ? 'signedOut' : 'signedIn'))
      .catch(() => active && setStatus('signedOut'));
    return () => {
      active = false;
    };
    // 설정은 앱이 시작할 때 한 번만 한다.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const signIn = useCallback(async (tokens: TokenResponse) => {
    await startSession(tokens);
    setStatus('signedIn');
  }, []);

  const signOut = useCallback(async () => {
    const refreshToken = await tokenStore.load().catch(() => null);
    if (refreshToken !== null) {
      // 서버에 알리지 못해도(연결 끊김 등) 기기에서는 로그아웃한다. 남은 refresh token은 30일 뒤 만료된다(ADR 0009).
      await logout({ refreshToken }).catch(() => undefined);
    }
    await endSession();
    queryClient.clear();
    setStatus('signedOut');
  }, [queryClient, tokenStore]);

  const value = useMemo(() => ({ status, signIn, signOut }), [status, signIn, signOut]);
  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>;
}

export function useSession(): SessionState {
  const state = useContext(SessionContext);
  if (state === null) {
    throw new Error('SessionProvider 안에서만 useSession을 쓸 수 있습니다.');
  }
  return state;
}
