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
        // 키보드가 열린 채 단추를 누르면 키보드만 닫히고 단추가 눌리지 않는 기본값('never')을 바꾼다. iOS는 키보드가
        // 입력칸을 가리지 않게 스크롤 여백을 맞춘다(React Native ScrollView의 두 속성 설명, docs/plans/app.md PR 3-1).
        <ScrollView contentContainerStyle={content} keyboardShouldPersistTaps="handled" automaticallyAdjustKeyboardInsets>
          {children}
        </ScrollView>
      ) : (
        <View style={[{ flex: 1 }, content]}>{children}</View>
      )}
    </SafeAreaView>
  );
}
