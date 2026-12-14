import { useQuery } from '@tanstack/react-query';
import { me, type MyAccount, type MyAccountScreenSize, ok } from '@woorizip/api-client';
import { queryKeys } from '@woorizip/core';
import type { ScreenSize } from '@woorizip/design-tokens';

/** 서버의 화면 크기 값(SMALL, MEDIUM, LARGE)을 앱의 단계로 바꾼다. 서버에 값이 생기면 이 표가 타입 검사에서 드러난다. */
const screenSizeFromAccount: Record<MyAccountScreenSize, ScreenSize> = {
  SMALL: 'small',
  MEDIUM: 'medium',
  LARGE: 'large',
};

export function accountScreenSize(size: MyAccountScreenSize): ScreenSize {
  return screenSizeFromAccount[size];
}

/** 내 계정(별명, 화면 크기, 가족). 서버가 실패로 답하면 ApiError를 던진다. */
export function fetchMyAccount(): Promise<MyAccount> {
  return ok(me());
}

/**
 * 화면이 내 계정을 다시 불러오지 않고 쓰는 시간. 로그인하면 세션이 계정을 불러온 뒤 바로 홈이 열리는데, 기본값(0)이면 홈이
 * 같은 계정을 한 번 더 부른다(docs/plans/app.md PR 3-1). 계정은 내 정보에서 바꿀 때만 바뀌고, 그 화면(PR 8)이 바꾼 뒤
 * 다시 불러오게 한다.
 */
export const MY_ACCOUNT_STALE_MS = 30_000;

/** 화면에서 내 계정을 불러온다. 쿼리 키는 packages/core에 있다. */
export function useMyAccount() {
  return useQuery({ queryKey: queryKeys.me(), queryFn: fetchMyAccount, staleTime: MY_ACCOUNT_STALE_MS });
}
