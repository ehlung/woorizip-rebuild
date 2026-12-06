import AsyncStorage from '@react-native-async-storage/async-storage';
import {
  color,
  defaultScreenSize,
  fontFamily,
  isScreenSize,
  maxFontSizeMultiplier,
  radius,
  type ScreenSize,
  sizeTokens,
  stroke,
} from '@woorizip/design-tokens';
import { createContext, type ReactNode, useCallback, useContext, useEffect, useMemo, useState } from 'react';

/** 기기에 저장하는 화면 크기 단계의 키. 계정에도 저장하는 일은 가입·내 정보 화면 작업에서 한다(ADR 0015). */
export const SCREEN_SIZE_STORAGE_KEY = 'woorizip.screenSize';

type ScreenSizeState = { step: ScreenSize; setStep: (step: ScreenSize) => void };

const ScreenSizeContext = createContext<ScreenSizeState | null>(null);

/**
 * 화면 크기 단계(작게, 보통, 크게)를 앱 전체에 준다. 단계를 바꾸면 이 값을 읽는 모든 컴포넌트가 다시 그려져, 앱을 다시
 * 시작하지 않아도 글자, 간격, 단추가 함께 바뀐다(A-75). 기기에 저장해 두고, 저장된 값이 없으면 보통으로 시작한다.
 */
export function ScreenSizeProvider({ children, initialStep }: { children: ReactNode; initialStep?: ScreenSize }) {
  const [step, setStepState] = useState<ScreenSize>(initialStep ?? defaultScreenSize);

  useEffect(() => {
    if (initialStep !== undefined) {
      return;
    }
    let active = true;
    AsyncStorage.getItem(SCREEN_SIZE_STORAGE_KEY)
      .then((stored) => {
        if (active && isScreenSize(stored)) {
          setStepState(stored);
        }
      })
      .catch(() => {
        // 저장소를 읽지 못하면 기본 단계로 둔다. 다음에 단계를 고르면 다시 저장한다.
      });
    return () => {
      active = false;
    };
  }, [initialStep]);

  const setStep = useCallback((next: ScreenSize) => {
    setStepState(next);
    AsyncStorage.setItem(SCREEN_SIZE_STORAGE_KEY, next).catch(() => {
      // 저장하지 못해도 지금 화면에는 바로 적용한다.
    });
  }, []);

  const value = useMemo(() => ({ step, setStep }), [step, setStep]);
  return <ScreenSizeContext.Provider value={value}>{children}</ScreenSizeContext.Provider>;
}

/** 지금 단계의 토큰. 화면과 컴포넌트는 값을 직접 쓰지 않고 이것만 쓴다(ADR 0015, 린트 규칙 A-72). */
export function useTheme() {
  const state = useContext(ScreenSizeContext);
  if (state === null) {
    throw new Error('ScreenSizeProvider 안에서만 useTheme을 쓸 수 있습니다.');
  }
  return {
    step: state.step,
    setStep: state.setStep,
    size: sizeTokens[state.step],
    color,
    font: fontFamily,
    radius,
    stroke,
    maxFontSizeMultiplier,
  };
}

export type Theme = ReturnType<typeof useTheme>;
