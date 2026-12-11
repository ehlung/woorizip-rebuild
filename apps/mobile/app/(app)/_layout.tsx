import { Stack } from 'expo-router';

/**
 * 로그인한 사용자의 화면 묶음. RootNavigator가 로그인 상태일 때만 연다(Stack.Protected). 탭(홈, 보관함, 가족, 내 정보)과
 * 가족 유무에 따른 가족 연결 화면(PR 4)은 이 묶음 안에 만든다(docs/plans/app.md).
 */
export default function SignedInLayout() {
  return <Stack screenOptions={{ headerShown: false }} />;
}
