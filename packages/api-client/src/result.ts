import type { ApiProblem, ApiProblemCode } from './generated/api';

/** 서버가 오류로 답했다. {@link code}로 처리 방식을 정한다(packages/core의 오류 표). */
export class ApiError extends Error {
  readonly status: number;
  readonly problem: ApiProblem | undefined;

  constructor(status: number, body: unknown) {
    const problem = isApiProblem(body) ? body : undefined;
    super(problem?.detail ?? `HTTP ${status}`);
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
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

type GeneratedResponse = { status: number; data: unknown };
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
  throw new ApiError(response.status, response.data);
}

function isApiProblem(body: unknown): body is ApiProblem {
  return typeof body === 'object' && body !== null && 'code' in body && 'status' in body;
}
