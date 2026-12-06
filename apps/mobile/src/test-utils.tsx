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
