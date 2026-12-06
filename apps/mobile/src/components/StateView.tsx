import Ionicons from '@expo/vector-icons/Ionicons';
import type { ReactNode } from 'react';
import { ActivityIndicator, View } from 'react-native';
import { useTheme } from '../theme/ScreenSizeProvider';
import { AppText } from './AppText';
import { Button } from './Button';

/**
 * 공통 상태: 불러오는 중, 비어 있음, 불러오지 못함, AI 정리 중(ADR 0015, P-24). 오류 상태에는 항상 다음 행동(다시
 * 시도)을 함께 보여 주고, 빈 화면으로 두지 않는다(A-77).
 */
function StateLayout({ children }: { children: ReactNode }) {
  const theme = useTheme();
  return (
    <View
      style={{
        flex: 1,
        alignItems: 'center',
        justifyContent: 'center',
        gap: theme.size.space.gap,
        padding: theme.size.space.page,
      }}
    >
      {children}
    </View>
  );
}

export function LoadingState({ message = '불러오는 중이에요' }: { message?: string }) {
  const theme = useTheme();
  return (
    <StateLayout>
      <ActivityIndicator size="large" color={theme.color.accent.default} />
      <AppText tone="secondary" accessibilityLiveRegion="polite">
        {message}
      </AppText>
    </StateLayout>
  );
}

export function EmptyState({
  title,
  message,
  action,
}: {
  title: string;
  message?: string;
  action?: { label: string; onPress: () => void };
}) {
  return (
    <StateLayout>
      <AppText variant="title" style={{ textAlign: 'center' }}>
        {title}
      </AppText>
      {message && (
        <AppText tone="secondary" style={{ textAlign: 'center' }}>
          {message}
        </AppText>
      )}
      {action && <Button label={action.label} onPress={action.onPress} />}
    </StateLayout>
  );
}

export function ErrorState({
  message = '불러오지 못했어요. 잠시 뒤에 다시 해 주세요.',
  onRetry,
}: {
  message?: string;
  onRetry: () => void;
}) {
  const theme = useTheme();
  return (
    <StateLayout>
      <Ionicons name="cloud-offline-outline" size={theme.size.control.touch} color={theme.color.text.secondary} aria-hidden />
      <AppText style={{ textAlign: 'center' }} accessibilityRole="alert">
        {message}
      </AppText>
      <Button label="다시 시도" icon="refresh" onPress={onRetry} />
    </StateLayout>
  );
}

export function AnalyzingState({ message = 'AI가 정리하는 중이에요' }: { message?: string }) {
  const theme = useTheme();
  return (
    <View style={{ flexDirection: 'row', alignItems: 'center', gap: theme.size.space.inline }}>
      <ActivityIndicator color={theme.color.accent.default} />
      <AppText tone="secondary">{message}</AppText>
    </View>
  );
}
