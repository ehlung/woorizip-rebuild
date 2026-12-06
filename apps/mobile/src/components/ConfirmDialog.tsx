import { Modal, View } from 'react-native';
import { useTheme } from '../theme/ScreenSizeProvider';
import { AppText } from './AppText';
import { Button } from './Button';

type Props = {
  visible: boolean;
  title: string;
  message: string;
  confirmLabel: string;
  cancelLabel?: string;
  onConfirm: () => void;
  onCancel: () => void;
};

/**
 * 되돌릴 수 없는 일(다시 찍기, 삭제, 탈퇴) 전에 묻는 창. 시스템 alert 대신 쓴다(ADR 0015, P-24). 단추는 위아래로 놓아
 * 크게 단계에서도 글자가 잘리지 않게 한다.
 */
export function ConfirmDialog({ visible, title, message, confirmLabel, cancelLabel = '취소', onConfirm, onCancel }: Props) {
  const theme = useTheme();
  return (
    <Modal visible={visible} transparent animationType="fade" onRequestClose={onCancel}>
      <View
        style={{
          flex: 1,
          justifyContent: 'center',
          backgroundColor: theme.color.overlay.scrim,
          padding: theme.size.space.page,
        }}
      >
        <View
          accessibilityViewIsModal
          style={{
            borderRadius: theme.radius.card,
            backgroundColor: theme.color.background.default,
            padding: theme.size.space.page,
            gap: theme.size.space.gap,
          }}
        >
          <AppText variant="title" accessibilityRole="header">
            {title}
          </AppText>
          <AppText tone="secondary">{message}</AppText>
          <View style={{ gap: theme.size.space.inline, marginTop: theme.size.space.inline }}>
            <Button label={confirmLabel} onPress={onConfirm} />
            <Button label={cancelLabel} variant="secondary" onPress={onCancel} />
          </View>
        </View>
      </View>
    </Modal>
  );
}
