import type { ApiProblem, ApiProblemCode } from './generated/api';

/** 서버가 오류로 답했다. {@link code}로 처리 방식을 정한다(packages/core의 오류 표). */
export class ApiError extends Error {
  readonly status: number;
  readonly problem: ApiProblem | undefined;
  /**
   * 다시 시도할 수 있을 때까지 남은 초. 서버는 로그인 잠금, 초대 코드 잠금, 다시 찍기 제한, 인증 코드 요청 제한에
   * `Retry-After` 헤더로 준다(서버 `ApiException.retryAfter`, RFC 9110 10.2.3). 헤더가 없거나 초가 아니면 undefined다.
   */
  readonly retryAfterSeconds: number | undefined;

  constructor(status: number, body: unknown, headers?: Headers) {
    const problem = isApiProblem(body) ? body : undefined;
    super(problem?.detail ?? `HTTP ${status}`);
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
    this.retryAfterSeconds = parseRetryAfter(headers?.get('Retry-After') ?? null);
  }

  get code(): ApiProblemCode | undefined {
    return this.problem?.code;
  }
}

/** 서버에 닿지 못했다(연결 끊김, 시간 초과 등). 다시 시도하면 될 수 있다. */
export class NetworkError extends Error {
  /** fetch가 던진 원래 오류 */
  readonly reason: unknown;

  constructor(reason?: unknown) {
    super('서버에 연결하지 못했습니다.');
    this.name = 'NetworkError';
    this.reason = reason;
  }
}

type GeneratedResponse = { status: number; data: unknown; headers?: Headers };
type SuccessStatus = 200 | 201 | 202 | 204;

/**
 * 생성된 요청 함수의 결과에서 성공 응답의 data만 꺼낸다. 실패 응답이면 {@link ApiError}를 던진다. TanStack Query는 던진
 * 오류로 실패를 안다.
 */
export async function ok<R extends GeneratedResponse>(
  request: Promise<R>,
): Promise<Extract<R, { status: SuccessStatus }>['data']> {
  const response = await request;
  if (response.status >= 200 && response.status < 300) {
    return response.data as Extract<R, { status: SuccessStatus }>['data'];
  }
  throw new ApiError(response.status, response.data, response.headers);
}

/** 서버는 `Retry-After`를 0 이상의 정수 초로만 준다. 날짜 형식은 쓰지 않으므로 읽지 않는다. */
function parseRetryAfter(value: string | null): number | undefined {
  if (value === null || !/^\d+$/.test(value.trim())) {
    return undefined;
  }
  return Number(value.trim());
}

function isApiProblem(body: unknown): body is ApiProblem {
  return typeof body === 'object' && body !== null && 'code' in body && 'status' in body;
}
