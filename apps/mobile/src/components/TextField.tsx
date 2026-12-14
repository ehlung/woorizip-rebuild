import { type Ref, useId } from 'react';
import { TextInput, type TextInputInstance, type TextInputProps, View } from 'react-native';
import { useTheme } from '../theme/ScreenSizeProvider';
import { AppText } from './AppText';

type Props = Omit<TextInputProps, 'style'> & {
  label: string;
  /** 입력값이 맞지 않을 때 칸 아래에 보여 줄 안내. 있으면 테두리도 강조색으로 바뀐다 */
  error?: string;
  hint?: string;
  /** 다음 칸으로 넘어갈 때(focus) 쓴다 */
  ref?: Ref<TextInputInstance>;
};

/** 이름표가 붙은 입력칸. 높이는 터치 영역 이상이고 글자는 본문 크기다. */
export function TextField({ label, error, hint, ref, ...rest }: Props) {
  const theme = useTheme();
  const describedBy = useId();
  const message = error ?? hint;

  return (
    <View style={{ gap: theme.size.space.inline }}>
      <AppText variant="caption" weight="semibold">
        {label}
      </AppText>
      <TextInput
        ref={ref}
        accessibilityLabel={label}
        accessibilityHint={message}
        aria-describedby={message ? describedBy : undefined}
        maxFontSizeMultiplier={theme.maxFontSizeMultiplier}
        placeholderTextColor={theme.color.text.secondary}
        style={{
          minHeight: theme.size.control.touch,
          borderRadius: theme.radius.field,
          borderWidth: theme.stroke.control,
          borderColor: error ? theme.color.accent.default : theme.color.border.strong,
          backgroundColor: theme.color.background.default,
          paddingHorizontal: theme.size.space.gap,
          fontFamily: theme.font.regular,
          fontSize: theme.size.font.body,
          color: theme.color.text.primary,
        }}
        {...rest}
      />
      {message && (
        <AppText nativeID={describedBy} variant="caption" tone={error ? 'accent' : 'secondary'}>
          {message}
        </AppText>
      )}
    </View>
  );
}
