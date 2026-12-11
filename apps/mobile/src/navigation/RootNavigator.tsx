import { Stack } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { useEffect } from 'react';
import { useSession } from '../data/session';

/**
 * 로그인 상태로 화면 묶음을 나눈다(Expo Router 문서 "Authentication"의 Stack.Protected, docs/plans/app.md PR 3-1).
 *
 * - 로그아웃: 시작(welcome, 화면 A-01)과 로그인(login, 화면 A-02)
 * - 로그인: (app) 묶음. 지금은 임시 홈 하나이고, 탭은 화면 PR에서 이 묶음 안에 만든다.
 *
 * 막힌 화면을 열거나 상태가 바뀌어 지금 화면이 막히면 묶음의 redirectTo로 옮긴다. redirectTo가 없으면 갈 수 있는 첫
 * 화면으로 가는데, 테스트에서 시작 화면 대신 로그인 화면이 열려 정해 두었다. 그래서 화면마다 로그인 여부를 보고 이동시키는
 * 코드를 두지 않는다.
 * - 로그인하면 홈으로 간다.
 * - 사용자가 로그아웃하면 시작 화면으로 간다.
 * - 서버가 refresh token을 거부해 세션이 끝나면(expired) 로그인 화면으로 간다(ADR 0009 "재발급이 실패하면 로그인 화면으로
 *   보낸다"). 다시 로그인하라는 안내와 같은 화면이다.
 *
 * 기기에서 refresh token을 읽는 동안(loading)은 시작 화면(splash)으로 가려 두고, 다 읽으면 걷는다. 그동안은 로그아웃
 * 묶음이 뒤에서 그려진다.
 */
export function RootNavigator() {
  const { status, expired } = useSession();
  const signedIn = status === 'signedIn';

  useEffect(() => {
    if (status !== 'loading') {
      SplashScreen.hideAsync().catch(() => {});
    }
  }, [status]);

  return (
    <Stack screenOptions={{ headerShown: false }}>
      <Stack.Protected guard={signedIn} redirectTo={expired ? '/login' : '/welcome'}>
        <Stack.Screen name="(app)" />
      </Stack.Protected>
      <Stack.Protected guard={!signedIn} redirectTo="/">
        <Stack.Screen name="welcome" />
        <Stack.Screen name="login" />
      </Stack.Protected>
    </Stack>
  );
}
