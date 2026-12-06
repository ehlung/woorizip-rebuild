import type { ReactNode } from 'react';
import { ScrollView, View } from 'react-native';
import { type Edge, SafeAreaView } from 'react-native-safe-area-context';
import { useTheme } from '../theme/ScreenSizeProvider';

type Props = {
  children: ReactNode;
  /** 내용이 화면보다 길 수 있으면 스크롤한다 */
  scroll?: boolean;
  edges?: Edge[];
};

/** 화면의 바탕. 안전 영역을 비우고 단계의 좌우 여백과 묶음 간격을 준다. */
export function Screen({ children, scroll = false, edges = ['top', 'bottom'] }: Props) {
  const theme = useTheme();
  const content = {
    paddingHorizontal: theme.size.space.page,
    paddingVertical: theme.size.space.gap,
    gap: theme.size.space.section,
  };
  return (
    <SafeAreaView edges={edges} style={{ flex: 1, backgroundColor: theme.color.background.default }}>
      {scroll ? (
        <ScrollView contentContainerStyle={content}>{children}</ScrollView>
      ) : (
        <View style={[{ flex: 1 }, content]}>{children}</View>
      )}
    </SafeAreaView>
  );
}
