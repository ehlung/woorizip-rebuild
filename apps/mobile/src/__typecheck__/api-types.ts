/**
 * A-27: 앱 코드는 서버 명세에서 생성한 타입을 그대로 쓴다. 명세에 없는 필드를 쓰거나, null일 수 있는 필드를 확인 없이 쓰면
 * 타입 검사(npm run typecheck)에서 실패한다. 아래 줄들이 오류를 내지 않으면 @ts-expect-error가 쓰이지 않은 것으로 보고
 * 타입 검사가 실패한다. 즉 생성 타입이 느슨해지면(any 등) 이 파일이 깨진다.
 *
 * 서버에서 필드 이름을 바꾸면 CI(api.yml)가 클라이언트 다시 생성을 강제하고(A-28), 다시 생성된 타입으로 mobile.yml이 앱 타입
 * 검사를 돌려 그 필드를 쓰는 앱 코드를 찾아낸다.
 */
import type { AnswerCard, MyAccount, TokenResponse } from '@woorizip/api-client';

declare const tokens: TokenResponse;
declare const card: AnswerCard;
declare const account: MyAccount;

// @ts-expect-error 명세에 없는 필드
export const missingField = tokens.accessTokn;

// @ts-expect-error null일 수 있는 요약을 확인 없이 문자열로 쓸 수 없다
export const summary: string = card.summary;

// @ts-expect-error 가족이 없을 수 있다
export const familyName: string = account.family.name;

// 필수 필드는 확인 없이 쓴다.
export const title: string = card.title;
