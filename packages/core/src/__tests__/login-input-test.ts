import { checkLoginInput } from '../login-input';

describe('로그인 입력 검사', () => {
  test('빈 칸이면 칸마다 적어 달라고 안내한다', () => {
    expect(checkLoginInput('', '')).toEqual({ email: '이메일을 적어 주세요.', password: '비밀번호를 적어 주세요.' });
    expect(checkLoginInput('   ', 'pw')).toEqual({ email: '이메일을 적어 주세요.' });
  });

  test('@가 없거나 공백이 섞인 이메일은 주소를 다시 확인해 달라고 한다', () => {
    expect(checkLoginInput('mom.example.com', 'pw').email).toBe('이메일 주소를 다시 확인해 주세요.');
    expect(checkLoginInput('mom @example.com', 'pw').email).toBe('이메일 주소를 다시 확인해 주세요.');
  });

  test('앞뒤 공백은 지운 뒤 보고, 나머지 형식은 서버에 맡긴다', () => {
    expect(checkLoginInput('  mom@example.com ', 'pw')).toEqual({});
    expect(checkLoginInput('mom@example', ' ')).toEqual({});
  });
});
