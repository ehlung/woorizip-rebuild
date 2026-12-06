import { View } from 'react-native';
import { useTheme } from '../theme/ScreenSizeProvider';
import { AppText } from './AppText';

type Props = { label: string; tone?: 'neutral' | 'accent' };

/** "12주차", "AI 정리 중"처럼 짧은 상태를 알약 모양으로 보여 준다. 누를 수 없다. */
export function Chip({ label, tone = 'neutral' }: Props) {
  const theme = useTheme();
  const look =
    tone === 'accent'
      ? { background: theme.color.accent.subtle, text: 'accent' as const }
      : { background: theme.color.background.subtle, text: 'secondary' as const };
  return (
    <View
      style={{
        alignSelf: 'flex-start',
        borderRadius: theme.radius.full,
        backgroundColor: look.background,
        paddingHorizontal: theme.size.space.gap,
        paddingVertical: theme.size.space.inline / 2,
      }}
    >
      <AppText variant="caption" weight="semibold" tone={look.text}>
        {label}
      </AppText>
    </View>
  );
}
