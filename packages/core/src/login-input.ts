/** 로그인 입력칸마다의 안내. 문제가 없는 칸은 비어 있다. */
export type LoginInputErrors = { email?: string; password?: string };

/**
 * 로그인 입력을 보내기 전에 앱에서 보는 것. 빈 칸과 `@`가 없는 이메일만 막고, 형식과 길이는 서버가 본다(서버의
 * `LoginRequest` 검증, docs/plans/app.md PR 3-1). 2단계의 웹도 같이 쓴다(03-architecture 10장).
 */
export function checkLoginInput(email: string, password: string): LoginInputErrors {
  const errors: LoginInputErrors = {};
  const trimmed = email.trim();
  if (trimmed.length === 0) {
    errors.email = '이메일을 적어 주세요.';
  } else if (!/^[^\s@]+@[^\s@]+$/.test(trimmed)) {
    errors.email = '이메일 주소를 다시 확인해 주세요.';
  }
  if (password.length === 0) {
    errors.password = '비밀번호를 적어 주세요.';
  }
  return errors;
}
