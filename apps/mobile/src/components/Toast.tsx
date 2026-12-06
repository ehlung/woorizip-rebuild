import { createContext, type ReactNode, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { AccessibilityInfo, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useTheme } from '../theme/ScreenSizeProvider';
import { AppText } from './AppText';

/** 짧은 알림을 보여 주는 시간. 어르신도 읽을 수 있게 넉넉히 둔다 */
export const TOAST_DURATION_MS = 4000;

type ToastState = { show: (message: string) => void };

const ToastContext = createContext<ToastState | null>(null);

/** 화면 아래쪽에 잠깐 떠서 일이 끝났음을 알린다("반응을 남겼어요"). 화면 읽기 프로그램에도 읽어 준다. */
export function ToastProvider({ children }: { children: ReactNode }) {
  const theme = useTheme();
  const insets = useSafeAreaInsets();
  const [message, setMessage] = useState<string | null>(null);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const show = useCallback((next: string) => {
    if (timer.current) {
      clearTimeout(timer.current);
    }
    setMessage(next);
    AccessibilityInfo.announceForAccessibility(next);
    timer.current = setTimeout(() => setMessage(null), TOAST_DURATION_MS);
  }, []);

  useEffect(
    () => () => {
      if (timer.current) {
        clearTimeout(timer.current);
      }
    },
    [],
  );

  const value = useMemo(() => ({ show }), [show]);
  return (
    <ToastContext.Provider value={value}>
      {children}
      {message && (
        <View
          pointerEvents="none"
          accessibilityLiveRegion="polite"
          style={{
            position: 'absolute',
            left: theme.size.space.page,
            right: theme.size.space.page,
            bottom: insets.bottom + theme.size.space.section,
            borderRadius: theme.radius.button,
            backgroundColor: theme.color.background.inverse,
            paddingHorizontal: theme.size.space.page,
            paddingVertical: theme.size.space.gap,
          }}
        >
          <AppText tone="inverse" weight="semibold">
            {message}
          </AppText>
        </View>
      )}
    </ToastContext.Provider>
  );
}

export function useToast() {
  const state = useContext(ToastContext);
  if (state === null) {
    throw new Error('ToastProvider 안에서만 useToast를 쓸 수 있습니다.');
  }
  return state;
}
