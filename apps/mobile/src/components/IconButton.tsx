import Ionicons from '@expo/vector-icons/Ionicons';
import { Pressable } from 'react-native';
import { useTheme } from '../theme/ScreenSizeProvider';

type Props = {
  icon: keyof typeof Ionicons.glyphMap;
  /** 아이콘만 있는 단추도 화면 읽기 프로그램이 읽을 이름이 있어야 한다(ADR 0015) */
  accessibilityLabel: string;
  onPress: () => void;
  /** plain은 바탕 위, subtle은 옅은 동그라미, overlay는 영상 장면 위 */
  variant?: 'plain' | 'subtle' | 'overlay';
  testID?: string;
};

/** 아이콘만 있는 동그란 단추. 크기는 단계의 터치 영역이다. */
export function IconButton({ icon, onPress, variant = 'plain', ...rest }: Props) {
  const theme = useTheme();
  const look = {
    plain: { background: 'transparent', color: theme.color.text.primary },
    subtle: { background: theme.color.background.subtle, color: theme.color.text.primary },
    overlay: { background: theme.color.overlay.scrim, color: theme.color.text.inverse },
  }[variant];

  return (
    <Pressable
      accessibilityRole="button"
      onPress={onPress}
      hitSlop={theme.size.space.inline}
      style={({ pressed }) => ({
        width: theme.size.control.touch,
        height: theme.size.control.touch,
        borderRadius: theme.radius.full,
        backgroundColor: look.background,
        alignItems: 'center',
        justifyContent: 'center',
        opacity: pressed ? 0.7 : 1,
      })}
      {...rest}
    >
      <Ionicons name={icon} size={theme.size.control.icon} color={look.color} aria-hidden />
    </Pressable>
  );
}
