import type { RefreshTokenStore } from '@woorizip/api-client';
import * as SecureStore from 'expo-secure-store';

/** SecureStore 키. 값은 refresh token 원문이다(ADR 0009). access token은 저장하지 않고 메모리에만 둔다. */
export const REFRESH_TOKEN_KEY = 'woorizip.refreshToken';

/**
 * refresh token을 기기의 보안 저장소(SecureStore)에 둔다. Android는 앱을 지우면 값도 지워지고, iOS는 같은 번들 ID로
 * 다시 설치하면 남을 수 있지만 보장되지 않는다(Expo SecureStore 문서).
 */
export const secureTokenStore: RefreshTokenStore = {
  load: () => SecureStore.getItemAsync(REFRESH_TOKEN_KEY),
  save: (refreshToken) => SecureStore.setItemAsync(REFRESH_TOKEN_KEY, refreshToken),
  clear: () => SecureStore.deleteItemAsync(REFRESH_TOKEN_KEY),
};
