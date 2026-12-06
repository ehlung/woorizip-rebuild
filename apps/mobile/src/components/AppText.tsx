import type { FontWeightName } from '@woorizip/design-tokens';
import { Text, type TextProps } from 'react-native';
import { type Theme, useTheme } from '../theme/ScreenSizeProvider';

export type TextVariant = 'caption' | 'body' | 'title' | 'display';
export type TextTone = keyof Theme['color']['text'];

type Props = TextProps & { variant?: TextVariant; weight?: FontWeightName; tone?: TextTone };

const defaultWeight: Record<TextVariant, FontWeightName> = {
  caption: 'regular',
  body: 'regular',
  title: 'bold',
  display: 'extrabold',
};

/**
 * 앱의 모든 글자. 크기와 줄 간격은 지금 단계의 토큰을 따르고, 기기의 글자 크기 배율은 상한까지만 곱한다(ADR 0015).
 */
export function AppText({ variant = 'body', weight, tone = 'primary', style, ...rest }: Props) {
  const theme = useTheme();
  return (
    <Text
      maxFontSizeMultiplier={theme.maxFontSizeMultiplier}
      style={[
        {
          fontFamily: theme.font[weight ?? defaultWeight[variant]],
          fontSize: theme.size.font[variant],
          lineHeight: theme.size.lineHeight[variant],
          color: theme.color.text[tone],
        },
        style,
      ]}
      {...rest}
    />
  );
}
