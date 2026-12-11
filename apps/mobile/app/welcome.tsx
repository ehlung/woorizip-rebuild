import { useRouter } from 'expo-router';
import { View } from 'react-native';
import { AppText, Button, Screen } from '../src/components';
import { DevLinks } from '../src/dev/DevLinks';
import { useTheme } from '../src/theme/ScreenSizeProvider';

/**
 * 시작 화면(user-flows 화면 A-01). 로그아웃 상태로 앱을 켜면 처음 보인다. 로고 자리에는 서비스 이름 글자를 둔다. 앱
 * 아이콘 그림이 아직 Expo 기본 그림이라서다(docs/plans/app.md PR 3-1). 초대 링크의 코드를 보관하는 일은 1단계다.
 */
export default function WelcomeScreen() {
  const router = useRouter();
  const theme = useTheme();
  return (
    <Screen>
      <View style={{ flex: 1, justifyContent: 'center', gap: theme.size.space.gap }}>
        <AppText variant="display" accessibilityRole="header">
          우리.zip
        </AppText>
        <AppText tone="secondary">매주 하나의 질문에 영상으로 답하며, 가족의 얼굴과 목소리를 함께 쌓아요.</AppText>
      </View>
      <Button label="시작하기" testID="welcome-start" onPress={() => router.push('/login')} />
      <DevLinks />
    </Screen>
  );
}
