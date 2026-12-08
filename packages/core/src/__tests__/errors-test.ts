import { ApiError, NetworkError } from '@woorizip/api-client';
import { describeError, errorTable } from '../errors';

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

  test('모든 문구는 비어 있지 않고 앱 말투(해요체)로 끝난다', () => {
    for (const [code, { message }] of Object.entries(errorTable)) {
      expect({ code, ok: /요\.$/.test(message) }).toEqual({ code, ok: true });
    }
  });
});
