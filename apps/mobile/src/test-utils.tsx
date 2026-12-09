import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { ScreenSize } from '@woorizip/design-tokens';
import { render } from '@testing-library/react-native';
import type { ReactElement } from 'react';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { ToastProvider } from './components';
import { ScreenSizeProvider } from './theme/ScreenSizeProvider';

const metrics = {
  frame: { x: 0, y: 0, width: 390, height: 844 },
  insets: { top: 0, left: 0, right: 0, bottom: 0 },
};

/** 앱과 같은 공급자로 감싸 그린다. RNTL v14의 render는 비동기라 await해야 한다. initialStep을 주면 저장소를 읽지 않고 그 단계로 시작한다. */
export async function renderWithTheme(ui: ReactElement, initialStep?: ScreenSize) {
  return await render(
    <SafeAreaProvider initialMetrics={metrics}>
      <ScreenSizeProvider initialStep={initialStep}>
        <ToastProvider>{ui}</ToastProvider>
      </ScreenSizeProvider>
    </SafeAreaProvider>,
  );
}

/**
 * 테스트용 QueryClient. 실패를 다시 시도하지 않아 오류 상태를 바로 본다(TanStack Query 문서 "Testing").
 * gcTime을 Infinity로 두어 캐시 정리 타이머(기본 5분)를 만들지 않는다. 타이머가 남으면 jest 워커가
 * 제때 끝나지 않는다는 경고가 난다(`@tanstack/query-core`의 removable.js: Infinity면 예약하지 않음).
 */
export function createTestQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: Infinity }, mutations: { retry: false, gcTime: Infinity } },
  });
}

/** renderWithTheme에 QueryClient를 더해 그린다. 테스트마다 새 QueryClient를 써서 서로 섞이지 않게 한다. */
export async function renderWithQuery(ui: ReactElement, client: QueryClient = createTestQueryClient()) {
  const result = await renderWithTheme(<QueryClientProvider client={client}>{ui}</QueryClientProvider>, 'medium');
  return { ...result, client };
}
