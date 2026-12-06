/**
 * A-71: 정의되지 않은 토큰을 쓰면 타입 검사(npm run typecheck)에서 실패한다. 아래 줄들이 오류가 나지 않으면
 * @ts-expect-error가 쓰이지 않은 것으로 보고 타입 검사가 실패한다. 즉 토큰이 생기거나 타입이 느슨해지면 이 파일이 깨진다.
 */
import { color, radius, sizeTokens } from '..';

// @ts-expect-error 없는 색상 토큰
export const missingColor = color.text.tertiary;

// @ts-expect-error 없는 단계
export const missingStep = sizeTokens.huge;

// @ts-expect-error 없는 크기 토큰
export const missingSize = sizeTokens.medium.font.headline;

// @ts-expect-error 없는 모서리 토큰
export const missingRadius = radius.huge;
