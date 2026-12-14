import { QueryClientProvider } from '@tanstack/react-query';
import { fontFamily } from '@woorizip/design-tokens';
import { useFonts } from 'expo-font';
import * as SplashScreen from 'expo-splash-screen';
import { useEffect, useState } from 'react';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { ToastProvider } from '../src/components';
import { connectQueryManagers, createQueryClient } from '../src/data/query-client';
import { SessionProvider } from '../src/data/session';
import { RootNavigator } from '../src/navigation/RootNavigator';
import { ScreenSizeProvider } from '../src/theme/ScreenSizeProvider';

// 글꼴과 로그인 상태를 다 읽기 전에는 시작 화면(splash)을 그대로 둔다. 기본 글꼴로 잠깐 그리거나 로그인 화면이
// 잠깐 보였다가 홈으로 바뀌어 보이지 않게 한다. 걷는 일은 RootNavigator가 로그인 상태를 다 읽은 뒤에 한다.
SplashScreen.preventAutoHideAsync().catch(() => {});

const fonts = {
  [fontFamily.regular]: require('../assets/fonts/Pretendard-Regular.otf'),
  [fontFamily.semibold]: require('../assets/fonts/Pretendard-SemiBold.otf'),
  [fontFamily.bold]: require('../assets/fonts/Pretendard-Bold.otf'),
  [fontFamily.extrabold]: require('../assets/fonts/Pretendard-ExtraBold.otf'),
};

export default function RootLayout() {
  const [loaded, error] = useFonts(fonts);
  const [queryClient] = useState(createQueryClient);

  useEffect(() => connectQueryManagers(), []);

  // 글꼴을 불러오지 못해도 앱은 연다. 기기 기본 글꼴로 보인다.
  if (!loaded && !error) {
    return null;
  }

  return (
    <SafeAreaProvider>
      <ScreenSizeProvider>
        <ToastProvider>
          <QueryClientProvider client={queryClient}>
            <SessionProvider>
              <RootNavigator />
            </SessionProvider>
          </QueryClientProvider>
        </ToastProvider>
      </ScreenSizeProvider>
    </SafeAreaProvider>
  );
}
