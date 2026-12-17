import { ApiError, NetworkError } from '@woorizip/api-client';
import { describeError, errorTable, formatWait } from '../errors';

describe('오류 표', () => {
  test('연결 실패는 연결을 확인하라는 문구와 다시 시도다', () => {
    expect(describeError(new NetworkError(new TypeError('Network request failed')))).toEqual({
      message: '인터넷 연결을 확인하고 다시 시도해 주세요.',
      action: 'retry',
    });
  });

  test('서버 오류 코드는 표의 문구와 다음 행동이다', () => {
    const error = new ApiError(409, { status: 409, code: 'FAMILY_FULL', detail: '가족 인원이 가득 찼습니다.' });

    expect(describeError(error)).toBe(errorTable.FAMILY_FULL);
  });

  test('코드 없는 401은 다시 로그인이고, 코드 없는 다른 오류는 다시 시도다', () => {
    expect(describeError(new ApiError(401, undefined)).action).toBe('signIn');
    expect(describeError(new ApiError(502, '<html>')).action).toBe('retry');
    expect(describeError(new Error('?')).action).toBe('retry');
  });

  test('잠긴 오류는 서버가 준 남은 시간(Retry-After)을 문구에 넣는다', () => {
    const locked = (seconds: string) =>
      new ApiError(429, { status: 429, code: 'LOGIN_LOCKED' }, new Headers({ 'Retry-After': seconds }));

    expect(describeError(locked('30'))).toEqual({
      message: '로그인에 여러 번 실패했어요. 30초 뒤에 다시 해 주세요.',
      action: 'fix',
    });
    expect(describeError(locked('61')).message).toBe('로그인에 여러 번 실패했어요. 2분 뒤에 다시 해 주세요.');
    expect(describeError(locked('soon')).message).toBe(errorTable.LOGIN_LOCKED.message);
    expect(describeError(new ApiError(429, { status: 429, code: 'LOGIN_LOCKED' })).message).toBe(
      errorTable.LOGIN_LOCKED.message,
    );
  });

  test('코드 요청 횟수를 넘은 오류도 남은 시간을 문구에 넣는다', () => {
    const limited = (seconds: string) =>
      new ApiError(429, { status: 429, code: 'TOO_MANY_REQUESTS' }, new Headers({ 'Retry-After': seconds }));

    expect(describeError(limited('40')).message).toBe('요청이 너무 많아요. 40초 뒤에 다시 시도해 주세요.');
    expect(describeError(limited('85800')).message).toBe('요청이 너무 많아요. 24시간 뒤에 다시 시도해 주세요.');
    expect(describeError(new ApiError(429, { status: 429, code: 'TOO_MANY_REQUESTS' })).message).toBe(
      errorTable.TOO_MANY_REQUESTS.message,
    );
  });

  test('1시간부터는 시간으로 올림해 쓴다', () => {
    expect([formatWait(3540), formatWait(3541), formatWait(3600), formatWait(3601), formatWait(86_400)]).toEqual([
      '59분',
      '1시간',
      '1시간',
      '2시간',
      '24시간',
    ]);
  });

  test('남은 시간은 1분 아래면 초, 1분부터는 분으로 올림해 쓴다', () => {
    expect([formatWait(0), formatWait(30), formatWait(59), formatWait(60), formatWait(61), formatWait(900)]).toEqual([
      '1초',
      '30초',
      '59초',
      '1분',
      '2분',
      '15분',
    ]);
  });

  test('모든 문구는 비어 있지 않고 앱 말투(해요체)로 끝난다', () => {
    for (const [code, { message }] of Object.entries(errorTable)) {
      expect({ code, ok: /요\.$/.test(message) }).toEqual({ code, ok: true });
    }
  });
});
