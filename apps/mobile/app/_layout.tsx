import { QueryClientProvider } from '@tanstack/react-query';
import { fontFamily } from '@woorizip/design-tokens';
import { useFonts } from 'expo-font';
import { Stack } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { useEffect, useState } from 'react';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { ToastProvider } from '../src/components';
import { connectQueryManagers, createQueryClient } from '../src/data/query-client';
import { SessionProvider } from '../src/data/session';
import { ScreenSizeProvider } from '../src/theme/ScreenSizeProvider';

// 글꼴을 다 불러오기 전에는 시작 화면을 그대로 둔다. 기본 글꼴로 잠깐 그렸다가 바뀌어 보이지 않게 한다.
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

  useEffect(() => {
    if (loaded || error) {
      SplashScreen.hideAsync().catch(() => {});
    }
  }, [loaded, error]);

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
              <Stack screenOptions={{ headerShown: false }} />
            </SessionProvider>
          </QueryClientProvider>
        </ToastProvider>
      </ScreenSizeProvider>
    </SafeAreaProvider>
  );
}
