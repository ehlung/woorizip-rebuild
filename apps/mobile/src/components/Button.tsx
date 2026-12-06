import Ionicons from '@expo/vector-icons/Ionicons';
import { ActivityIndicator, Pressable, View } from 'react-native';
import { useTheme } from '../theme/ScreenSizeProvider';
import { AppText } from './AppText';

type Variant = 'primary' | 'secondary' | 'ghost';

type Props = {
  label: string;
  onPress: () => void;
  variant?: Variant;
  icon?: keyof typeof Ionicons.glyphMap;
  disabled?: boolean;
  /** 요청 중에는 다시 누를 수 없고, 화면 읽기 프로그램에 바쁨 상태로 알린다 */
  loading?: boolean;
  /** 화면 읽기 프로그램이 글자와 다르게 읽어야 할 때만 쓴다 */
  accessibilityLabel?: string;
  testID?: string;
};

/** 화면의 주요 단추. 높이는 단계의 단추 높이이고, 어떤 단계에서도 터치 영역보다 작지 않다(A-74). */
export function Button({
  label,
  onPress,
  variant = 'primary',
  icon,
  disabled = false,
  loading = false,
  accessibilityLabel,
  ...rest
}: Props) {
  const theme = useTheme();
  const inactive = disabled || loading;
  const palette = {
    primary: { background: theme.color.accent.default, tone: 'onAccent' as const },
    secondary: { background: theme.color.background.subtle, tone: 'primary' as const },
    ghost: { background: theme.color.background.default, tone: 'primary' as const },
  }[variant];
  const background = disabled ? theme.color.background.subtle : palette.background;
  const tone = disabled ? 'disabled' : palette.tone;

  return (
    <Pressable
      accessibilityRole="button"
      // 아이콘 글꼴 문자가 이름에 섞이지 않게, 화면 읽기 프로그램은 단추의 글자를 그대로 읽는다.
      accessibilityLabel={accessibilityLabel ?? label}
      accessibilityState={{ disabled: inactive, busy: loading }}
      disabled={inactive}
      onPress={onPress}
      style={({ pressed }) => ({
        minHeight: theme.size.control.button,
        borderRadius: theme.radius.button,
        backgroundColor: background,
        opacity: pressed ? 0.85 : 1,
        paddingHorizontal: theme.size.space.page,
        justifyContent: 'center',
      })}
      {...rest}
    >
      <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: theme.size.space.inline }}>
        {loading ? (
          <ActivityIndicator color={theme.color.text[tone]} />
        ) : (
          icon && <Ionicons name={icon} size={theme.size.control.icon} color={theme.color.text[tone]} aria-hidden />
        )}
        <AppText weight="bold" tone={tone}>
          {label}
        </AppText>
      </View>
    </Pressable>
  );
}
