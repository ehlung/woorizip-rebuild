import AsyncStorage from '@react-native-async-storage/async-storage';

/**
 * 이 기기에서 마지막으로 로그인한 이메일의 키. 어느 이메일로 가입했는지 잊은 사용자를 위해 로그인 화면에 미리 채운다
 * (docs/plans/auth.md 남은 일, docs/plans/app.md PR 3-1). 이메일만으로는 로그인할 수 없어 SecureStore가 아니라 화면 크기
 * 단계와 같은 AsyncStorage에 둔다. 비밀번호는 저장하지 않는다.
 */
export const REMEMBERED_EMAIL_KEY = 'woorizip.lastEmail';

/** 기억한 이메일. 없거나 읽지 못하면 null이다. */
export async function loadRememberedEmail(): Promise<string | null> {
  try {
    return await AsyncStorage.getItem(REMEMBERED_EMAIL_KEY);
  } catch {
    return null;
  }
}

/** 세션을 시작한 이메일을 기억한다. 로그아웃해도 지우지 않는다. 저장하지 못해도 로그인은 이어 간다. */
export async function rememberEmail(email: string): Promise<void> {
  try {
    await AsyncStorage.setItem(REMEMBERED_EMAIL_KEY, email.trim());
  } catch {
    // 다음 로그인 때 다시 저장한다.
  }
}
