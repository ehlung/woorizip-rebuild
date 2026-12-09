import { useRouter } from 'expo-router';
import { AppText, Button, Screen } from '../src/components';

/** 임시 홈. 실제 홈("이번 주 얼굴들")은 docs/plans/app.md의 PR 5에서 만든다. */
export default function HomeScreen() {
  const router = useRouter();
  return (
    <Screen>
      <AppText variant="display">우리.zip</AppText>
      <AppText tone="secondary">앱 화면을 만드는 중이에요.</AppText>
      {__DEV__ && <Button label="컴포넌트 미리보기" variant="secondary" onPress={() => router.push('/dev/components')} />}
      {__DEV__ && <Button label="녹화 형식 확인" variant="secondary" onPress={() => router.push('/dev/recording')} />}
    </Screen>
  );
}
