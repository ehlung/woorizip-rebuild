import { focusManager, onlineManager, QueryClient } from '@tanstack/react-query';
import { ApiError, NetworkError } from '@woorizip/api-client';
import * as Network from 'expo-network';
import { AppState, Platform } from 'react-native';

/** 다시 시도할 최대 횟수. 연결 실패와 서버 오류(5xx)만 다시 시도한다. */
const MAX_RETRIES = 2;

/**
 * 불러오기를 다시 시도할지 정한다. 4xx는 다시 보내도 같은 답이 오므로 다시 시도하지 않는다. 연결 실패와 서버 오류만
 * 다시 시도한다(TanStack Query의 기본값은 모든 실패를 세 번 다시 시도한다).
 */
export function shouldRetry(failureCount: number, error: unknown): boolean {
  if (failureCount >= MAX_RETRIES) {
    return false;
  }
  return error instanceof NetworkError || (error instanceof ApiError && error.status >= 500);
}

/** 앱에서 쓰는 QueryClient. 변경 요청(mutation)은 같은 일을 두 번 하지 않도록 자동으로 다시 보내지 않는다. */
export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: shouldRetry },
      mutations: { retry: false },
    },
  });
}

/**
 * 앱이 앞으로 오면 화면의 데이터를 다시 불러오고, 연결이 끊기면 불러오기를 멈췄다가 연결되면 다시 한다. React Native에는
 * 브라우저의 창 포커스와 온라인 이벤트가 없어 직접 연결한다(TanStack Query 문서 "React Native"). 정리 함수를 돌려준다.
 */
export function connectQueryManagers(): () => void {
  const appState = AppState.addEventListener('change', (status) => {
    if (Platform.OS !== 'web') {
      focusManager.setFocused(status === 'active');
    }
  });
  onlineManager.setEventListener((setOnline) => {
    Network.getNetworkStateAsync()
      .then((state) => setOnline(state.isConnected !== false))
      .catch(() => {});
    const subscription = Network.addNetworkStateListener((state) => setOnline(state.isConnected !== false));
    return () => subscription.remove();
  });
  return () => appState.remove();
}
