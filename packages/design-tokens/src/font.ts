/**
 * 글꼴과 모서리 토큰. 글꼴은 Pretendard 하나(SIL OFL 1.1)이고, React Native는 사용자 글꼴의 굵기를 fontWeight로 고르면
 * 플랫폼마다 다르게 보여 굵기마다 따로 등록한 이름을 쓴다(docs/plans/app.md).
 */
export const fontFamily = {
  regular: 'Pretendard-Regular',
  semibold: 'Pretendard-SemiBold',
  bold: 'Pretendard-Bold',
  extrabold: 'Pretendard-ExtraBold',
} as const;

export type FontWeightName = keyof typeof fontFamily;

export const radius = {
  /** 얼굴 장면 카드, 영상 */
  card: 22,
  /** 단추, 반응 단추 */
  button: 16,
  /** 입력칸 */
  field: 14,
  /** 동그라미, 알약 모양 */
  full: 999,
} as const;
