import { View } from 'react-native';
import { useTheme } from '../theme/ScreenSizeProvider';
import { AppText } from './AppText';
import { IconButton } from './IconButton';

type Props = {
  title: string;
  /** 있으면 왼쪽에 뒤로 가기 단추를 둔다 */
  onBack?: () => void;
};

/** 화면 위쪽 제목줄. 제목은 화면 읽기 프로그램이 머리말로 읽는다. */
export function Header({ title, onBack }: Props) {
  const theme = useTheme();
  return (
    <View style={{ flexDirection: 'row', alignItems: 'center', gap: theme.size.space.inline, minHeight: theme.size.control.touch }}>
      {onBack && <IconButton icon="chevron-back" accessibilityLabel="뒤로" onPress={onBack} />}
      <AppText variant="title" accessibilityRole="header" style={{ flex: 1 }}>
        {title}
      </AppText>
    </View>
  );
}
