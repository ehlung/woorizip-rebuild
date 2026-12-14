import type { ScreenSize } from '@woorizip/design-tokens';

/**
 * 화면 크기 단계의 이름. 임시 홈과 컴포넌트 미리보기가 쓰고, 가입의 화면 크기 선택(화면 A-06)과 내 정보의 화면 크기
 * (화면 M-03)도 같은 이름을 쓴다(user-flows 5장).
 */
export const screenSizeLabel: Record<ScreenSize, string> = { small: '작게', medium: '보통', large: '크게' };
