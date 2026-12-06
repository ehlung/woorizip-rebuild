/**
 * 화면 크기 단계와 크기 토큰 (ADR 0015).
 *
 * 글자, 줄 간격, 간격, 단추 높이, 터치 영역, 아이콘, 얼굴 동그라미가 단계마다 함께 바뀐다. 컴포넌트는 지금 단계의 값을
 * 읽기만 하므로 단계를 바꾸면 화면 전체가 함께 바뀐다. 숫자는 플랫폼 단위(React Native의 dp, 웹의 CSS px)다.
 */
export const screenSizes = ['small', 'medium', 'large'] as const;

export type ScreenSize = (typeof screenSizes)[number];

/** 저장된 단계가 없을 때(로그인 전, 처음 설치) 쓰는 단계 */
export const defaultScreenSize: ScreenSize = 'medium';

/** 어떤 단계, 어떤 글자도 이 크기 아래로 내려가지 않는다(ADR 0015의 글자 크기 하한, P-23) */
export const fontSizeFloor = 14;

/** 모든 단계의 터치 영역 하한. Android 권장값 48dp를 따른다(ADR 0015) */
export const touchTargetMinimum = 48;

/**
 * 기기 글자 크기 배율의 상한(React Native maxFontSizeMultiplier). 크게 단계에 기기 배율을 곱해도 화면이 깨지지 않는 값을
 * 실기기에서 정한다(ADR 0015 후속 작업). 1.3은 실기기 확인 전 임시 값이다(docs/plans/app.md).
 */
export const maxFontSizeMultiplier = 1.3;

export type SizeTokens = {
  font: { caption: number; body: number; title: number; display: number };
  lineHeight: { caption: number; body: number; title: number; display: number };
  space: {
    /** 화면 좌우 여백 */
    page: number;
    /** 같은 묶음 안의 간격 */
    gap: number;
    /** 묶음과 묶음 사이 */
    section: number;
    /** 아이콘과 글자처럼 한 줄 안의 간격 */
    inline: number;
  };
  control: {
    /** 주요 단추 높이 */
    button: number;
    /** 누를 수 있는 모든 것의 최소 높이와 너비 */
    touch: number;
    icon: number;
    /** 홈 위쪽의 가족 얼굴 동그라미 */
    avatar: number;
    /** 녹화 단추 */
    record: number;
  };
};

export const sizeTokens: Record<ScreenSize, SizeTokens> = {
  small: {
    font: { caption: 14, body: 17, title: 20, display: 26 },
    lineHeight: { caption: 20, body: 26, title: 26, display: 34 },
    space: { page: 18, gap: 12, section: 20, inline: 8 },
    control: { button: 54, touch: 48, icon: 22, avatar: 60, record: 80 },
  },
  medium: {
    font: { caption: 15, body: 19, title: 23, display: 30 },
    lineHeight: { caption: 22, body: 28, title: 30, display: 39 },
    space: { page: 20, gap: 14, section: 24, inline: 8 },
    control: { button: 60, touch: 52, icon: 24, avatar: 68, record: 88 },
  },
  large: {
    font: { caption: 17, body: 22, title: 27, display: 35 },
    lineHeight: { caption: 25, body: 33, title: 35, display: 46 },
    space: { page: 22, gap: 16, section: 28, inline: 10 },
    control: { button: 68, touch: 60, icon: 28, avatar: 76, record: 96 },
  },
};

/** 단계와 관계없이 같은 선 굵기 */
export const stroke = {
  hairline: 1,
  /** 입력칸 테두리, 눌린 반응 단추 테두리 */
  control: 2,
  /** 가족 얼굴 동그라미의 테두리 */
  ring: 3,
} as const;

export function isScreenSize(value: unknown): value is ScreenSize {
  return typeof value === 'string' && (screenSizes as readonly string[]).includes(value);
}
