import { ApiError, NetworkError, type ApiProblemCode } from '@woorizip/api-client';

/**
 * 오류가 났을 때 화면이 할 다음 행동(03-architecture 10장). 오류 상태에는 항상 다음 행동을 함께 보여 준다(ADR 0015).
 * - retry: 다시 시도 단추를 보여 준다.
 * - signIn: 로그인이 끝났다. 공통 HTTP 계층이 세션을 끝냈으므로 로그인 화면으로 간다.
 * - fix: 사용자가 입력이나 선택을 고치면 된다. 문구를 입력칸 가까이에 보여 준다.
 */
export type ErrorAction = 'retry' | 'signIn' | 'fix';

export type ErrorDescription = { message: string; action: ErrorAction };

/**
 * 서버 오류 코드마다 화면 문구와 다음 행동. 문구는 서버 ErrorCode의 문구를 앱 말투로 옮겼다. 서버에 코드가 생기면 클라이언트를
 * 다시 생성할 때 이 표에 없는 코드가 타입 검사에서 드러난다.
 */
export const errorTable: Record<ApiProblemCode, ErrorDescription> = {
  BAD_REQUEST: { message: '요청을 처리하지 못했어요. 다시 시도해 주세요.', action: 'retry' },
  VALIDATION_FAILED: { message: '입력한 내용을 다시 확인해 주세요.', action: 'fix' },
  UNAUTHORIZED: { message: '다시 로그인해 주세요.', action: 'signIn' },
  FORBIDDEN: { message: '이 내용을 볼 수 있는 권한이 없어요.', action: 'retry' },
  NOT_FOUND: { message: '찾을 수 없어요. 지워졌을 수 있어요.', action: 'retry' },
  METHOD_NOT_ALLOWED: { message: '요청을 처리하지 못했어요. 다시 시도해 주세요.', action: 'retry' },
  UNSUPPORTED_MEDIA_TYPE: { message: '요청을 처리하지 못했어요. 다시 시도해 주세요.', action: 'retry' },
  TOO_MANY_REQUESTS: { message: '요청이 너무 많아요. 잠시 뒤에 다시 시도해 주세요.', action: 'retry' },
  EMAIL_CODE_INVALID: { message: '인증 코드가 맞지 않아요.', action: 'fix' },
  EMAIL_CODE_EXPIRED: { message: '인증 코드를 쓸 수 없어요. 코드를 다시 받아 주세요.', action: 'fix' },
  SIGNUP_TOKEN_INVALID: { message: '가입 시간이 지났어요. 이메일 인증부터 다시 해 주세요.', action: 'fix' },
  EMAIL_ALREADY_REGISTERED: { message: '이미 가입한 이메일이에요.', action: 'fix' },
  PASSWORD_RESET_TOKEN_INVALID: { message: '재설정 시간이 지났어요. 코드 확인부터 다시 해 주세요.', action: 'fix' },
  ALREADY_IN_FAMILY: { message: '이미 가족에 들어가 있어요.', action: 'fix' },
  FAMILY_FULL: { message: '가족 인원이 가득 찼어요. 한 가족은 20명까지 함께할 수 있어요.', action: 'fix' },
  NICKNAME_TAKEN: { message: '가족에 같은 별명이 있어요. 이 가족에서 쓸 다른 별명을 적어 주세요.', action: 'fix' },
  INVITE_CODE_INVALID: { message: '초대 코드가 맞지 않아요. 다시 확인해 주세요.', action: 'fix' },
  INVITE_CODE_LOCKED: { message: '초대 코드를 여러 번 잘못 입력했어요. 잠시 뒤에 다시 해 주세요.', action: 'fix' },
  LOGIN_FAILED: { message: '이메일 또는 비밀번호가 맞지 않아요.', action: 'fix' },
  LOGIN_LOCKED: { message: '로그인에 여러 번 실패했어요. 잠시 뒤에 다시 해 주세요.', action: 'fix' },
  PASSWORD_RESET_REQUIRED: { message: '로그인에 너무 많이 실패했어요. 비밀번호를 재설정해 주세요.', action: 'fix' },
  PASSWORD_INCORRECT: { message: '비밀번호가 맞지 않아요.', action: 'fix' },
  REFRESH_TOKEN_INVALID: { message: '로그인이 끝났어요. 다시 로그인해 주세요.', action: 'signIn' },
  QUESTION_NOT_CURRENT: { message: '이번 주 질문이 바뀌었어요. 새 질문을 확인해 주세요.', action: 'retry' },
  RETAKE_LIMIT_EXCEEDED: { message: '오늘은 더 다시 찍을 수 없어요. 내일 다시 해 주세요.', action: 'fix' },
  UPLOAD_NOT_COMPLETED: { message: '영상이 아직 다 올라가지 않았어요. 다시 올려 주세요.', action: 'retry' },
  UPLOAD_INVALID: { message: '영상의 형식이나 크기가 맞지 않아요. 다시 찍어 주세요.', action: 'fix' },
  UPLOAD_SESSION_EXPIRED: { message: '올릴 수 있는 시간이 지났어요. 처음부터 다시 올려 주세요.', action: 'retry' },
  // AI 워커가 쓰는 내부 API의 코드라 앱 화면에는 나오지 않는다.
  ANALYSIS_RESULT_REJECTED: { message: '요청을 처리하지 못했어요. 다시 시도해 주세요.', action: 'retry' },
  INTERNAL_ERROR: { message: '잠시 문제가 생겼어요. 다시 시도해 주세요.', action: 'retry' },
};

const network: ErrorDescription = { message: '인터넷 연결을 확인하고 다시 시도해 주세요.', action: 'retry' };
const unknown: ErrorDescription = { message: '잠시 문제가 생겼어요. 다시 시도해 주세요.', action: 'retry' };

/**
 * 잠겨서 기다려야 하는 오류. 서버가 남은 시간(Retry-After)을 주면 문구의 "잠시 뒤에"를 "30초 뒤에"처럼 바꾼다
 * (docs/plans/auth.md 2026-11-26과 2026-12-17, docs/plans/app.md PR 3-1).
 */
const waitCodes: ReadonlySet<ApiProblemCode> = new Set<ApiProblemCode>([
  'LOGIN_LOCKED',
  'INVITE_CODE_LOCKED',
  'TOO_MANY_REQUESTS',
]);

/**
 * 남은 초를 화면에 쓸 말로 바꾼다. 1분 이상은 분으로, 1시간 이상은 시간으로 올림한다. 짧게 알려 주고 일찍 다시 시도해 또
 * 막히지 않게 한다.
 */
export function formatWait(seconds: number): string {
  if (seconds < 60) {
    return `${Math.max(1, Math.ceil(seconds))}초`;
  }
  const minutes = Math.ceil(seconds / 60);
  return minutes < 60 ? `${minutes}분` : `${Math.ceil(minutes / 60)}시간`;
}

/** 요청에서 난 오류를 화면 문구와 다음 행동으로 바꾼다. */
export function describeError(error: unknown): ErrorDescription {
  if (error instanceof NetworkError) {
    return network;
  }
  if (error instanceof ApiError) {
    const code = error.code;
    if (code === undefined) {
      return error.status === 401 ? errorTable.UNAUTHORIZED : unknown;
    }
    const described = errorTable[code];
    if (waitCodes.has(code) && error.retryAfterSeconds !== undefined) {
      return { ...described, message: described.message.replace('잠시 뒤에', `${formatWait(error.retryAfterSeconds)} 뒤에`) };
    }
    return described;
  }
  return unknown;
}
