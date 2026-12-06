import type { ReactNode } from 'react';
import { View } from 'react-native';
import { useTheme } from '../theme/ScreenSizeProvider';

/** 옅은 바탕의 묶음. 안의 요소 사이에 단계의 간격을 준다. */
export function Card({ children }: { children: ReactNode }) {
  const theme = useTheme();
  return (
    <View
      style={{
        borderRadius: theme.radius.card,
        backgroundColor: theme.color.background.subtle,
        padding: theme.size.space.page,
        gap: theme.size.space.gap,
      }}
    >
      {children}
    </View>
  );
}
