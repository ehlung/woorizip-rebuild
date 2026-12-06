/**
 * 색상 토큰 (ADR 0015, docs/plans/app.md "이번 주 얼굴들").
 *
 * 원시 색상표(palette)와 의미 토큰(color)을 나눈다. 화면과 컴포넌트는 의미 토큰만 쓴다. 색상은 화면 크기 단계와 관계없이
 * 같고, 글자색과 배경색의 조합은 아래 contrastPairs에 적어 대비 기준을 테스트로 확인한다(A-73).
 */
export const palette = {
  white: '#FFFFFF',
  gray50: '#F2F4F6',
  gray100: '#E5E8EB',
  gray200: '#D1D6DB',
  gray500: '#6B7684',
  gray700: '#4E5968',
  gray900: '#191F28',
  coral50: '#FFF1EB',
  coral200: '#F2C2A6',
  coral600: '#C44B27',
  coral700: '#B23F1C',
  red500: '#E8452C',
} as const;

export const color = {
  background: {
    /** 화면 바탕 */
    default: palette.white,
    /** 카드, 입력칸, 누르지 않은 반응 단추 */
    subtle: palette.gray50,
    /** 화면 크기 단계 고르기처럼 반전된 영역 */
    inverse: palette.gray900,
  },
  text: {
    primary: palette.gray900,
    secondary: palette.gray700,
    /** 비활성 단추의 글자. 비활성이어도 3:1을 지킨다(ADR 0015, P-22) */
    disabled: palette.gray500,
    inverse: palette.white,
    /** 강조 배경(accent.subtle) 위의 글자, 눌린 반응 */
    accent: palette.coral700,
    /** 강조색(accent.default) 위의 글자 */
    onAccent: palette.white,
  },
  accent: {
    default: palette.coral600,
    subtle: palette.coral50,
  },
  border: {
    /** 장식 선(구분선). 글자가 아니라 대비 기준이 없다 */
    subtle: palette.gray100,
    /** 입력칸 테두리처럼 알아봐야 하는 선 */
    strong: palette.gray500,
  },
  /** 가족 얼굴 동그라미의 테두리. 답함, AI 정리 중, 아직 */
  status: {
    answered: palette.coral600,
    analyzing: palette.coral200,
    pending: palette.gray200,
  },
  overlay: {
    /** 영상 장면 위에 글자를 얹을 때 까는 막. 장면이 흰색이어도 글자가 읽히게 한다 */
    scrim: 'rgba(17, 20, 26, 0.72)',
  },
  /** 녹화 단추 */
  record: palette.red500,
} as const;

export type ColorTokens = typeof color;

/** 글자가 놓이는 곳마다 글자색, 배경색, 지켜야 할 대비. 배경이 반투명이면 backdrop 위에 겹친 색으로 잰다. */
export type ContrastPair = {
  where: string;
  text: string;
  background: string;
  backdrop?: string;
  minimum: 4.5 | 3;
};

export const contrastPairs: readonly ContrastPair[] = [
  { where: '바탕 위 본문', text: color.text.primary, background: color.background.default, minimum: 4.5 },
  { where: '바탕 위 보조 글자', text: color.text.secondary, background: color.background.default, minimum: 4.5 },
  { where: '카드 위 본문', text: color.text.primary, background: color.background.subtle, minimum: 4.5 },
  { where: '카드 위 보조 글자', text: color.text.secondary, background: color.background.subtle, minimum: 4.5 },
  { where: '비활성 단추 글자', text: color.text.disabled, background: color.background.subtle, minimum: 3 },
  { where: '강조 단추 글자', text: color.text.onAccent, background: color.accent.default, minimum: 4.5 },
  { where: '눌린 반응, 강조 배경 위 글자', text: color.text.accent, background: color.accent.subtle, minimum: 4.5 },
  { where: '바탕 위 강조 글자', text: color.text.accent, background: color.background.default, minimum: 4.5 },
  { where: '반전 영역 글자', text: color.text.inverse, background: color.background.inverse, minimum: 4.5 },
  {
    where: '영상 장면 위 글자(장면이 흰색일 때)',
    text: color.text.inverse,
    background: color.overlay.scrim,
    backdrop: palette.white,
    minimum: 4.5,
  },
];
