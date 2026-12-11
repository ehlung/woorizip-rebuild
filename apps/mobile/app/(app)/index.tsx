import type { ScreenSize } from '@woorizip/design-tokens';
import { View } from 'react-native';
import { AppText, Button, QueryView, Screen } from '../../src/components';
import { useMyAccount } from '../../src/data/account';
import { useSession } from '../../src/data/session';
import { DevLinks } from '../../src/dev/DevLinks';
import { useTheme } from '../../src/theme/ScreenSizeProvider';

const stepLabel: Record<ScreenSize, string> = { small: '작게', medium: '보통', large: '크게' };

/**
 * 임시 홈. 실제 홈("이번 주 얼굴들")은 docs/plans/app.md의 PR 5에서 만든다. 로그인을 확인할 수 있게 별명과 지금 화면 크기
 * 단계를 보여 준다. 로그아웃 단추의 원래 자리는 내 정보 > 계정(화면 M-07, PR 8)이고, 그때 여기서 뺀다.
 */
export default function HomeScreen() {
  const theme = useTheme();
  const session = useSession();
  const account = useMyAccount();
  return (
    <Screen scroll>
      <QueryView query={account}>
        {(me) => (
          <View style={{ gap: theme.size.space.gap }}>
            <AppText variant="display" accessibilityRole="header">
              {`${me.nickname}님, 반가워요.`}
            </AppText>
            <AppText tone="secondary">앱 화면을 만드는 중이에요.</AppText>
            <AppText tone="secondary">{`화면 크기: ${stepLabel[theme.step]}`}</AppText>
          </View>
        )}
      </QueryView>
      <Button label="로그아웃" variant="secondary" testID="home-sign-out" onPress={() => void session.signOut()} />
      <DevLinks />
    </Screen>
  );
}
