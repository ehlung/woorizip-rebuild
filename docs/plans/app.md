# 앱 화면 작업 계획

0단계의 모바일 앱 화면을 만드는 계획이다. 서버 API는 모두 만들어져 있고([STATUS.md](../STATUS.md)), 앱은 빈 홈 화면 하나뿐이다. 작업하면서 정한 것과 계획에서 바뀐 것을 날짜와 함께 이 문서에 적는다.

근거 문서: [user-flows.md](../user-flows.md)(흐름과 화면 목록), [03-architecture.md](../03-architecture.md) 10장(앱 구성), [ADR 0006](../adr/0006-repository-and-api-contract.md)(모노레포와 API 계약), [ADR 0007](../adr/0007-client-platform.md)(Expo, 실기기 확인), [ADR 0009](../adr/0009-auth-token.md)(토큰 저장과 401 재발급), [ADR 0015](../adr/0015-screen-size-and-accessibility.md)(화면 크기 3단계와 접근성), [ADR 0003](../adr/0003-video-upload.md)과 [ADR 0004](../adr/0004-failure-and-retry.md)(업로드, 녹화본 보존), [04-evaluation.md](../04-evaluation.md)의 A-01, A-06, A-12, A-18, A-27, A-29~A-32, A-45, A-61, A-71~A-77.

## 전체 구조

```txt
apps/mobile (Expo Router 화면)
  화면 -> 공통 컴포넌트 -> 디자인 토큰 (packages/design-tokens, 화면 크기 단계마다 값)
  서버 데이터: TanStack Query (쿼리 키는 packages/core)
  요청: packages/api-client (Orval 생성 함수)
        -> 공통 HTTP 계층: 인증 헤더, 401이면 재발급을 한 번만, 오류 코드를 화면 처리로 바꾸는 표
  토큰: refresh token은 SecureStore, access token은 메모리 (ADR 0009)
```

탭은 홈, 보관함, 가족, 내 정보 네 개이고, 촬영과 답변 상세처럼 한 가지 일에 집중하는 화면은 탭 바 없이 연다(user-flows 3장).

## PR 나누기

화면 번호는 user-flows 5장의 화면 ID이고, 평가 항목 번호는 04-evaluation의 assertion이다. 둘 다 A-로 시작하므로 화면에는 "화면"을 붙인다.

| 순서 | 내용 | 평가 항목 | 상태 |
| --- | --- | --- | --- |
| 0 | 디자인 방향(코드 PR 아님): 디자인 스킬로 새 시각 방향을 찾고, 토큰 값 초안과 세 단계 미리보기를 만든다 | | 방향 결정(2026-12-06, 이번 주 얼굴들). 토큰 값은 PR 1에서 정한다 |
| 1-1 | 화면 기반: 토큰 구조와 값, 글꼴, 화면 크기 단계(바꾸기, 기기에 저장), 공통 컴포넌트와 공통 상태, 화면 코드의 값 직접 쓰기를 막는 린트 규칙, 단위·화면 테스트 도구, 컴포넌트 미리보기 화면, Expo SDK 58로 올리기 | A-71~A-75 | 완료 ([#34](https://github.com/ehlung/woorizip-rebuild/pull/34), 2026-12-07) |
| 1-2 | API 응답 필드 표시(서버): 응답 필드를 필수로, 비어 있을 수 있는 필드를 null 허용으로 명세에 표시하고 앱용 클라이언트를 다시 생성한다 | | 완료 ([#37](https://github.com/ehlung/woorizip-rebuild/pull/37), 2026-12-07) |
| 1-3 | 데이터 기반: 공통 HTTP 계층, 토큰 저장(SecureStore), 401이면 재발급을 한 번만, TanStack Query, 오류 코드를 화면 처리로 바꾸는 표, 불러오기 실패를 공통 오류 상태로 보여 주는 장치 | A-27, A-29, A-45, A-77 | 완료 ([#38](https://github.com/ehlung/woorizip-rebuild/pull/38), 2026-12-08) |
| 1-4 | E2E 도구: Maestro, 앱이 켜지는 첫 흐름, iOS 시뮬레이터와 Android 에뮬레이터에서 도는 CI | | 완료 ([#39](https://github.com/ehlung/woorizip-rebuild/pull/39), 2026-12-09) |
| 2 | 녹화 형식 실기기 확인: 개발용 화면에서 3분 녹화, 파일의 해상도·코덱·컨테이너·크기를 iPhone에서 확인 | A-12, A-30(iOS) | 완료 ([#41](https://github.com/ehlung/woorizip-rebuild/pull/41), 2026-12-10) |
| 2-1 | E2E 시간 줄이기: 네이티브 코드가 그대로면 이전 출시용 빌드를 다시 쓰고 JS만 새로 넣기 | | 완료 ([#42](https://github.com/ehlung/woorizip-rebuild/pull/42), 2026-12-11) |
| 2-2 | E2E 배치: Android E2E를 PR의 필수 검사로 올리고, iOS E2E는 main 병합 뒤와 수동 실행에서 돌리기 | A-92, A-93 | 완료 ([#43](https://github.com/ehlung/woorizip-rebuild/pull/43), 2026-12-11) |
| 3-1 | 로그인과 화면 이동 기반: 시작(화면 A-01), 로그인(화면 A-02), 로그인 상태에 따라 화면 나누기, 한 번 로그인한 이메일 기억, 로그인하면 계정의 화면 크기 적용, 서버를 띄우는 Android E2E | A-76 | 완료 ([#45](https://github.com/ehlung/woorizip-rebuild/pull/45), 2026-12-14) |
| 3-1a | 앱 아이콘, 시작 화면 로고, 시작·로그인 화면 배치: 시안을 세 단계 크기로 만들어 고른 뒤 앱 아이콘(iOS, Android), 시작 화면(splash) 그림, 시작 화면(화면 A-01)의 로고를 넣고, 머리글 정렬과 화면 틀의 간격을 고친다 | | 할 일 |
| 3-2a | 가입과 비밀번호 재설정의 코드 요청 응답에 코드 만료 시각과 남은 초 넣기(서버). 화면 A-14와 A-12가 남은 시간을 보여 주는 데 쓴다 | | 완료 ([#44](https://github.com/ehlung/woorizip-rebuild/pull/44), 2026-12-14) |
| 3-2b | 가입과 비밀번호 재설정의 코드 요청 429에 다시 요청할 수 있을 때까지 남은 초(`Retry-After`) 넣기, 앱 오류 문구에 남은 시간 보여 주기(서버, `packages/core`). 화면 A-14와 A-12의 다시 보내기에 쓴다 | | 완료 ([#49](https://github.com/ehlung/woorizip-rebuild/pull/49), 2026-12-17) |
| 3-2 | 가입(화면 A-04, A-03, A-14, A-15, A-05, A-06). 코드 만료 시각과 남은 초를 응답에 넣는 서버 변경은 3-2a로 먼저 낸다(정한 것 2026-12-12) | | 할 일 |
| 3-3 | 비밀번호 재설정(화면 A-12, A-13). 코드 만료 시각과 남은 초는 3-2a에서 응답에 넣는다(정한 것 2026-12-12) | | 할 일 |
| 4 | 가족 만들기·참여·초대 코드 공유·가족 탭(화면 A-07~A-09, A-11, F-01) | | 할 일 |
| 5 | 홈·답변 상세·반응·제목과 요약 고치기·삭제(화면 H-01, H-04), 분석 중 polling | A-06(polling) | 할 일 |
| 6 | 촬영·업로드·다시 올리기(화면 H-02, H-03), 녹화본 보존, 백그라운드 업로드 | A-18, A-31 | 할 일 |
| 7 | 보관함(화면 R-01, R-02) | | 할 일 |
| 8-1 | 고른 화면 크기를 계정에 저장하는 API `PATCH /me`(서버). 화면 M-03이 쓴다 | A-76(서버) | 완료 ([#50](https://github.com/ehlung/woorizip-rebuild/pull/50), 2026-12-18) |
| 8 | 내 정보·화면 크기 바꾸기·로그아웃·회원 탈퇴(화면 M-01, M-03, M-07, M-09) | A-76 | 할 일 |
| 9 | 푸시: 알림 권한, 기기 토큰 등록과 해제, 알림을 눌러 화면 열기 | A-06(푸시), A-32 | 할 일 |

가입부터 답변까지 도는 E2E 시나리오(A-01)는 PR 3부터 흐름이 생길 때마다 늘린다. 서버가 필요한 흐름은 Android E2E에서만 돌린다(정한 것 2026-12-10). Android E2E는 PR의 필수 검사이고, iOS E2E는 main에 병합된 커밋과 수동 실행에서 돌아 테스트 배포할 커밋을 가린다(정한 것 2026-12-11). A-01의 "AI 제목·요약·썸네일 확인"은 AI 워커가 생긴 뒤에 이어 붙인다.

## 실기기와 외부 조건

| 대상 | 지금 | 확인하는 것 | 시점 |
| --- | --- | --- | --- |
| iPhone 실기기 | 있음 | 녹화 형식(A-30), 백그라운드 업로드(A-31) | PR 2, PR 6. Xcode로 로컬 개발용 빌드를 만들면 유료 계정 없이 설치할 수 있다(Expo 문서 "Development builds introduction") |
| 유료 Apple Developer 계정 | 2027년 1월 초 가입 예정 | iOS 푸시 인증서, 알림을 눌러 화면 열기(A-32) | 계정이 생긴 뒤 PR 9의 실기기 확인. 인증서를 만들려면 유료 계정이 필요하다(Expo 문서 "Push notifications setup") |
| Android 실기기 | 없음 | 녹화 형식과 크기(A-12, A-30의 Android), Android 푸시 | Android 폰을 쓸 수 있게 된 뒤. 그전에는 화면과 E2E를 Android 에뮬레이터에서 확인한다 |

- 푸시는 SDK 53부터 Expo Go에서 쓸 수 없어 개발용 빌드로 확인한다(Expo 문서 "Push notifications FAQ").
- 카메라(expo-camera)와 보안 저장소(expo-secure-store)는 Expo Go에도 들어 있다(각 문서의 지원 표).

## PR 1-1: 화면 기반

```txt
화면 (apps/mobile/app)
  -> 공통 컴포넌트 (apps/mobile/src/components)
  -> useTheme(): 지금 단계의 토큰 (ScreenSizeProvider, 단계는 기기에 저장)
  -> 디자인 토큰 (packages/design-tokens)
```

- Expo SDK를 57.0.7에서 58.1.1(React Native 0.88.1, React 19.3.0)로 올린다(아래 "정한 것"). `npx expo install --fix`로 앱 패키지를 SDK가 기대하는 버전에 맞춘다. [plans/auth.md](auth.md)의 "남은 일"에 있던 버전 불일치와 expo-router 취약점 3건을 여기서 처리한다.
- 디자인 토큰(`packages/design-tokens`):
  - 색상(`color.ts`): 원시 색상표와 의미 토큰. 흰 바탕, 글자 회색 세 가지(본문, 보조, 비활성), 강조 주홍(단추 바탕 #C44B27, 글자로 쓸 때 #B23F1C), 얼굴 동그라미의 상태 색(답함, 분석 중, 아직), 영상 장면 위 반투명 막. 글자색과 배경색 조합 10개를 `contrastPairs`에 적는다.
  - 크기(`size.ts`): 단계마다 아래 값을 가진다. 글자 크기 하한은 14, 터치 영역 하한은 48이다.

    | 단계 | 글자(작은 글자/본문/제목/큰 제목) | 단추 높이 | 터치 영역 | 아이콘 | 얼굴 동그라미 | 녹화 단추 | 좌우 여백 |
    | --- | --- | --- | --- | --- | --- | --- | --- |
    | 작게 | 14/17/20/26 | 54 | 48 | 22 | 60 | 80 | 18 |
    | 보통 | 15/19/23/30 | 60 | 52 | 24 | 68 | 88 | 20 |
    | 크게 | 17/22/27/35 | 68 | 60 | 28 | 76 | 96 | 22 |

  - 글꼴과 모서리(`font.ts`): Pretendard 400, 600, 700, 800. 모서리는 카드 22, 단추 16, 입력칸 14.
  - 대비 계산(`contrast.ts`): WCAG의 상대 휘도로 대비를 잰다. 반투명 배경은 아래에 깔리는 색과 합친 뒤 잰다.
- 앱(`apps/mobile`):
  - `ScreenSizeProvider`와 `useTheme()`: 단계를 바꾸면 이 값을 읽는 컴포넌트가 모두 다시 그려진다. 고른 단계는 기기(AsyncStorage `woorizip.screenSize`)에 저장하고, 저장값이 없거나 모르는 값이면 보통으로 시작한다. 계정에 저장하는 것(A-76)은 PR 3과 PR 8에서 한다.
  - 공통 컴포넌트: 글자, 단추, 아이콘 단추, 입력칸, 얼굴 동그라미(상태 테두리와 화면 읽기 프로그램용 이름), 칩, 카드, 머리글, 화면 틀, 확인 창, 짧은 알림, 공통 상태(로딩, 빈 화면, 오류와 다시 시도, 분석 중).
  - 글꼴: 시작할 때 expo-font로 불러오고, 다 불러올 때까지 시작 화면(splash)을 유지한다.
  - 린트 규칙(`eslint.config.js`): `app/`과 `src/`에서 색상 값(`#...`, `rgb()` 등)과 간격·크기 숫자(여백, 글자 크기, 너비, 모서리, 아이콘 `size` 등)를 직접 쓰면 오류다. 0은 허용하고, 테스트 파일과 테스트 도우미는 뺀다.
  - 컴포넌트 미리보기 화면(`app/dev/components.tsx`): 개발 빌드에서만 열리고, 위에서 단계를 바꾸면 모든 컴포넌트가 함께 바뀐다.
- CI(`.github/workflows/mobile.yml`): 토큰과 앱 타입 검사, 린트, 테스트, expo-doctor. api.yml처럼 workflow는 모든 PR에서 돌고, 앱과 관계없는 변경이면 job을 건너뛴다. `mobile-changes`와 `mobile-test`를 main의 필수 검사(저장소 ruleset "main 필수 검사")에 넣었다(2026-12-06 사용자 결정).
- 확인:
  - A-71: `packages/design-tokens/src/__typecheck__/undefined-token.ts`가 없는 토큰 네 가지(색상, 단계, 크기, 모서리)를 `@ts-expect-error`로 쓴다. 없는 토큰이 오류가 나지 않으면 이 지시문이 쓰이지 않은 것이 되어 타입 검사가 실패한다.
  - A-72: 실제 설정으로 ESLint를 돌려, 화면 자리와 컴포넌트 자리에 둔 코드의 결과를 본다(`src/__tests__/lint-rule-test.ts`).
  - A-73, A-74: 토큰 테스트가 대비 조합마다 기준(4.5:1, 비활성 3:1)을 넘는지, 글자색 토큰이 모두 조합에 들어 있는지, 단계마다 터치 영역 48 이상, 단추가 터치 영역보다 작지 않은지, 글자가 하한 이상인지, 단계가 커지면 모든 크기가 함께 커지는지 본다.
  - A-75: 단계를 바꾸면 같은 화면에서 본문 글자와 단추 높이가 바뀌는지, 고른 단계가 다음 실행에도 남는지 본다.
- 2026-12-06 결과: 앱 테스트 36개(토큰 19, 린트 규칙 3, 화면 크기 단계 4, 공통 컴포넌트 10)가 통과하고, 타입 검사, 린트, expo-doctor 20개 검사가 통과했다. 대상을 일부러 망가뜨리면(없는 토큰 접근의 지시문 빼기, 규칙 끄기, 보조 글자색을 옅게, 작게 단계 터치 영역 44, 단계를 바꿔도 상태를 바꾸지 않기) 해당 테스트가 모두 실패했다. iOS 시뮬레이터(iPhone 17)에서 SDK 58 Expo Go로 홈과 미리보기 화면이 열리고 Pretendard로 그려지는 것을 확인했다.

## PR 1-2: API 응답 필드 표시

서버의 OpenAPI 명세에서 응답 스키마 22개(TokenResponse, AnswerCard 등)에 `required`가 없어, 앱용 생성 타입의 응답 필드가 모두 선택(`?`)으로 나왔다. 앱 코드가 필드마다 없는 경우를 처리해야 하고, 정말 비어 있을 수 있는 필드(분석 중인 답변의 요약 등)도 타입으로 구별되지 않는다. 요청 스키마는 검증 주석(`@NotBlank` 등)으로 `required`가 이미 있다.

- 응답에만 쓰이는 스키마의 속성은 모두 `required`로 표시한다. 서버는 null인 필드도 키를 빼지 않고 `null`로 보낸다(Jackson 기본값. `ApiProblem`만 null을 뺀다). 요청 스키마는 바꾸지 않는다.
- 비어 있을 수 있는 필드는 레코드 구성 요소에 `@Nullable`(JSpecify)을 달고, springdoc의 `springdoc.model-converters.java-nullable-property-customizer.enabled=true`로 명세 타입에 `null`을 더한다. springdoc 3.2.1 jar에서 확인한 동작: 이 설정은 기본으로 꺼져 있고, 이름이 `Nullable`인 주석이면 패키지와 관계없이 읽는다.
- 서비스 코드에서 확인한 null이 올 수 있는 필드: AnswerCard와 AnswerDetail의 `summary`, `thumbnailUrl`(분석 전이거나 썸네일이 없을 때), DeletionPreview의 `nextOwnerNickname`, InvitePreview의 `ownerNickname`, MyAccount의 `family`. 답변 `title`은 비어 있으면 질문 문구로 채우고, 영상 주소는 원본 영상 키가 DB에서 NOT NULL이라 null이 오지 않는다.
- 앱용 클라이언트를 다시 생성해, 필수 필드는 `?` 없이, null 허용 필드는 `string | null`처럼 나오는지 본다.
- 확인: `OpenApiSpecTest`가 명세에서 TokenResponse의 필드가 모두 필수인지, AnswerCard의 `summary`가 null을 허용하고 `title`은 허용하지 않는지, MyAccount의 `family`가 null을 허용하는지, 요청 스키마(EditRequest)와 ApiProblem의 필수 목록이 그대로인지 본다.
- 2026-12-07 결과: 응답 스키마 20개에 필수 목록이 생기고, 필수 목록이 없는 스키마는 요청 두 개(EditRequest, RegisterRequest)만 남았다. 다시 생성한 앱용 타입은 필수 필드가 `?` 없이, null 허용 필드가 `string | null`, `MyFamily | null`로 나온다. customizer를 빼거나 null 허용 설정을 끄면 명세 테스트가 실패했다. API 서버 테스트 253개 중 248개가 통과했다(5개는 실제 버킷 테스트라 건너뜀).

## PR 1-3: 데이터 기반

```txt
화면 -> useQuery / useMutation (TanStack Query, 쿼리 키는 packages/core)
     -> 생성된 요청 함수 (packages/api-client) -> apiFetch (공통 HTTP 계층)
          access token을 붙인다. 없거나 만료 30초 전이면 먼저 재발급한다
          401이면 재발급을 한 번만 하고(진행 중이면 그 결과를 기다림) 원래 요청을 한 번 더 보낸다
          재발급이 거부되면 토큰을 지우고 세션이 끝났다고 알린다 (로그인 화면은 PR 3)
     <- 성공이면 data, 실패면 ApiError(status, code), 연결 실패면 NetworkError
오류 -> describeError (packages/core): 화면 문구와 다음 행동(다시 시도, 다시 로그인, 입력 고치기)
불러오는 화면 -> QueryView: 로딩, 오류와 다시 시도, 빈 상태, 내용 (A-77)
```

- 서버 주소: `EXPO_PUBLIC_API_URL`에서 읽는다. Expo는 `process.env.EXPO_PUBLIC_*`를 점 표기로 쓴 곳만 번들에 넣고, 이 값은 앱 안에 그대로 보이므로 비밀값을 두지 않는다(Expo 문서 "Environment variables in Expo"). `apps/mobile/.env.example`만 커밋하고 `.env`는 저장소의 `.gitignore`대로 커밋하지 않는다. 값이 없으면 앱이 시작할 때 알린다.
- 토큰: refresh token은 SecureStore에, access token과 만료 시각은 메모리에 둔다(ADR 0009). 로그인과 가입이 받은 토큰을 저장하는 함수(`startSession`)와 지우는 함수(`endSession`)를 두고, 화면은 PR 3에서 붙인다. Android는 앱을 지우면 SecureStore 값도 지워지고, iOS는 같은 번들 ID로 다시 설치하면 남을 수 있지만 보장되지 않는다(Expo SecureStore 문서).
- 인증이 필요 없는 요청: 명세에서 인증을 요구하지 않는 API 9개가 모두 `/auth/` 아래에 있다(로그인, 로그아웃, 토큰 재발급, 가입, 비밀번호 재설정). 이 경로에는 토큰을 붙이지 않고 401에도 재발급하지 않는다. 명세가 바뀌어 이 규칙이 어긋나면 테스트가 실패하게 한다.
- 재발급 실패: 서버가 거부하면(401) 토큰을 지운다. 연결이 끊겼거나 서버 오류(5xx, 429)면 토큰을 지우지 않고 그 오류를 돌려준다. 잠깐 연결이 끊겼다고 로그아웃되지 않게 한다(ADR 0009 판단 기준 3).
- TanStack Query: 연결 실패와 5xx만 두 번까지 다시 시도하고 4xx는 다시 시도하지 않는다. 변경 요청(mutation)은 자동으로 다시 보내지 않는다. 앱이 앞으로 오면 다시 불러오고(AppState), 연결 상태는 expo-network로 알린다(TanStack Query 문서 "React Native").
- 오류 표: 서버 오류 코드(`ApiProblemCode`)마다 화면 문구와 다음 행동을 `packages/core`에 둔다. 문구는 서버 `ErrorCode`의 문구를 앱 말투(해요체)로 옮긴다. 모든 코드가 표에 있는지는 타입 검사가 확인한다.
- 확인:
  - A-45: 요청 여러 개가 동시에 401을 받아도 재발급 요청은 한 번만 가고, 모두 새 토큰으로 다시 보내진다(가짜 fetch로 단위 테스트). 재발급을 한 번만 보내는 장치를 빼면 실패하는지 세 번 돌려 본다.
  - A-77: 불러오기에 실패한 화면이 빈 화면 대신 오류 문구와 다시 시도 단추를 보여 주고, 누르면 다시 불러온다.
  - A-27: 생성된 응답 타입에 없는 필드를 쓰면 앱 타입 검사가 실패한다(타입 검사 고정 파일). 서버 필드 이름을 바꿔 클라이언트를 다시 생성하면 그 필드를 쓰는 앱 코드가 실패하는 것도 한 번 확인한다. CI에서는 api.yml이 다시 생성을 강제하고(A-28), mobile.yml이 다시 생성된 타입으로 앱 타입 검사를 돌린다.
  - A-29: 앱과 공유 패키지 코드, API 서버 코드에 서비스 주소(`http://`, `https://`, IP, `localhost`)를 문자열로 쓴 곳이 없다. 우리 서비스가 아닌 외부 서비스 주소만 허용 목록에 둔다. Expo 푸시 주소의 기본값(설정으로 바꿀 수 있음)과, 설정의 버킷 이름과 리전으로 만드는 S3 업로드 주소다.
- 테스트 위치: API 클라이언트와 core의 테스트도 앱의 jest 설정(`roots`)으로 함께 돈다. 디자인 토큰 테스트와 같은 방식이다.
- 2026-12-07 결과: 앱 테스트 59개(공유 패키지 포함)와 API 서버의 서비스 주소 테스트가 통과하고, 네 패키지의 타입 검사, 린트, expo-doctor 20개 검사가 통과했다. 대상을 일부러 망가뜨리면 해당 테스트가 실패했다. 재발급을 한 번만 보내는 장치를 빼면 A-45 테스트가 세 번 모두 실패했고(재발급 5번), 오류 상태를 그리지 않으면 A-77, 앱과 서버 코드에 주소 문자열을 넣으면 A-29가 실패했다. A-27은 타입 검사 고정 파일의 지시문을 빼거나, 명세에서 AnswerCard의 `title` 이름을 바꿔 클라이언트를 다시 생성하면 앱 타입 검사가 실패했다. iOS 시뮬레이터(iPhone 17)에서 SDK 58 Expo Go로 앱이 오류 없이 켜졌다. 실제 서버와 주고받는 확인은 첫 화면이 서버를 부르는 PR 3에서 한다.

## PR 1-4: E2E 도구

```txt
출시용 빌드 (JS가 앱 안에 들어가 Metro 없이 돈다)
  iOS: expo prebuild -> xcodebuild (Release, 시뮬레이터용 .app) -> 시뮬레이터에 설치
  Android: expo prebuild -> gradle assembleRelease (.apk) -> 에뮬레이터에 설치
-> Maestro가 apps/mobile/e2e의 흐름(YAML)을 돌린다 (appId: com.woorizip.app)
CI(.github/workflows/e2e.yml): 앱이 바뀐 PR마다 iOS(macOS 실행기)와 Android(Linux 실행기)
```

- 앱 식별자: iOS `bundleIdentifier`와 Android `package`를 `com.woorizip.app`으로 정한다. Apple은 빌드를 올린 뒤에는 번들 ID를 바꿀 수 없고(App Store Connect 도움말 "App information"), Google Play는 application ID를 바꾸면 다른 앱으로 본다(Android 문서 "Configure the app module"). App Store 안에서 겹치는지는 유료 Apple Developer 계정으로 번들 ID를 등록할 때 확인된다.
- 빌드: `npx expo prebuild`가 ios, android 폴더를 만들고(이미 `.gitignore`에 있음), 그 폴더로 출시용 빌드를 만든다. Expo 문서는 이 빌드가 서명되지 않아 스토어에 낼 수 없다고 한다("Local app development"). E2E에는 충분하다.
- 첫 흐름: 앱을 켜면 홈의 서비스 이름과 안내 문구가 보인다. 출시용 빌드라 개발용 미리보기 단추는 없다. 가입부터 답변까지의 흐름(A-01)은 PR 3부터 화면이 생길 때마다 늘린다.
- CI: 앱이 실제로 실행하는 코드가 바뀐 PR마다 돌리되, 처음에는 필수 검사로 두지 않고 병합할 때 기다리지 않는다. 몇 번 돌려 안정적인 것을 확인한 뒤 필수 검사로 올린다. ADR 0016은 앱 화면 테스트를 테스트 배포 전 로컬에서만 돌리기로 했으므로, 바뀐 규칙은 [ADR 0021](../adr/0021-app-e2e-in-ci.md)로 썼다. 2026-12-11에 Android E2E를 필수 검사로 올리고 iOS E2E를 PR에서 뺐다(아래 "PR 2-2", [ADR 0022](../adr/0022-app-e2e-required-checks.md)).
- Android는 빌드할 CPU 구조를 고를 수 있게 한다(`ANDROID_ARCHITECTURES`, Gradle의 `-PreactNativeArchitectures`). CI는 에뮬레이터 구조(x86_64)만, Apple Silicon 컴퓨터는 arm64-v8a만 빌드한다.
- 로컬: Maestro CLI(Homebrew), CocoaPods(iOS 빌드에 필요), Android SDK 명령줄 도구와 에뮬레이터를 설치한다. Android 빌드는 JDK 17로 한다(React Native 문서 "Set Up Your Environment"는 JDK 17을 권하고 더 높은 버전은 문제가 생길 수 있다고 한다). 설치 명령은 루트 README에 있다.
- 2026-12-09 결과: 같은 흐름이 iOS 시뮬레이터(iPhone 17, Xcode 27.2)와 Android 에뮬레이터(API 34, arm64-v8a)에서 통과했다. 흐름의 기대 문구를 화면에 없는 글자로 바꾸면 실패했다. 처음 빌드는 iOS가 약 5분, Android가 33분(CPU 구조 네 가지, CMake 등 내려받기 포함) 걸렸다. Android를 arm64-v8a 하나만 다시 빌드하면 2분 12초였고(내려받은 도구는 다시 씀), APK에는 그 구조의 라이브러리만 들어갔다. CI 첫 실행(2026-12-09)에서 두 흐름 모두 통과했다. Android는 13분 32초, iOS는 약 35분(출시용 빌드 22분 30초, 시뮬레이터 켜기와 설치 8분 40초, 흐름 2분 50초)이 걸렸다.

## PR 2: 녹화 형식 실기기 확인

```txt
iPhone(개발용 빌드) -> 개발용 녹화 화면 (app/dev/recording.tsx, 개발 빌드에서만)
  설정 고르기: 기본값 / H.264 지정 / H.264와 비트레이트 상한
  CameraView(mode="video") -> recordAsync({ maxDuration: 180, codec }) -> 캐시 폴더의 파일
  -> 파일 크기와 iOS가 돌려준 코덱을 화면에 보여 주고, 공유(AirDrop 등)로 Mac에 보낸다
Mac: ffprobe로 해상도, 코덱, 프레임, 컨테이너(major_brand), 비트레이트를 읽는다
```

- 확인할 것: ADR 0007이 구현 초기에 실기기로 확인하라고 남긴 iOS 항목이다. 녹화 파일이 720p인가, 코덱이 H.264인가, 컨테이너가 mp4인가 mov인가, 3분 녹화가 100MB 미만인가(A-12, A-30의 iOS).
- 문서로 확인한 것(Expo SDK 58 "Camera"): `videoQuality`의 16:9 값(`720p` 등)은 Android에서만 쓴다. 녹화 코덱(`codec`)은 iOS에서만 고를 수 있고 값은 `avc1`, `hvc1` 등이다. `videoBitrate`는 iOS에서 코덱을 함께 정해야 쓴다. 기본 코덱과 컨테이너는 문서에 없다. `recordAsync`는 iOS에서 파일 주소와 함께 쓴 코덱을 돌려준다.
- 비트레이트 상한: 3분에 100MB 미만이 되려면 소리까지 합쳐 평균 약 4.4Mbps 아래여야 한다(100MB × 8 ÷ 180초). 소리 몫을 남겨 영상 3.5Mbps로 시험한다.
- 실행: Xcode로 개발용 빌드를 만들어 iPhone에 설치한다(`npx expo run:ios --device`, `expo-dev-client`). Expo 문서는 이것이 유료 Apple Developer 계정 없이 iPhone에 개발용 빌드를 설치하는 유일한 방법이라고 한다("Introduction to development builds"). iOS 16 이상은 기기에서 개발자 모드를 한 번 켠다(Expo 문서 "iOS Developer Mode"). 무료 Apple ID로 서명하는 방법은 설치하면서 확인했고 README에 적었다(Xcode의 Signing & Capabilities에서 Personal Team 고르기, iPhone 신뢰와 개발자 모드, 처음 실행할 때 개발자 앱 신뢰). 한 번 서명한 뒤에는 `ios`를 다시 만들어도 `expo run:ios`가 키체인의 인증서를 골라 서명했다.
- 권한 문구: 카메라와 마이크 권한 문구는 임시로 두고, 실제 촬영 화면(PR 6)에서 다시 정한다.
- 결과에 따라: 720p, H.264, mp4이고 100MB 미만이면 A-30(iOS)과 A-12를 통과로 바꾸고 ADR 0007의 후속 작업에 결과를 적는다. 아니면 비트레이트 지정, 서버 변환(ADR 0007), 업로드 조건 조정 가운데 사용자와 정한다.
- 이번에 하지 않는 것: Android. 실기기가 없고, 에뮬레이터 카메라는 실제 기기의 인코더와 달라 근거가 되지 않는다고 본다(판단).

### PR 2 결과 (2026-12-10, iPhone 실기기, 앞 카메라)

녹화본을 AirDrop으로 Mac에 옮겨 ffprobe로 읽었다. 세 번째까지는 10초씩 찍었고, 3분 크기는 전체 비트레이트로 짐작한 값이다. 소리는 모두 AAC 모노 약 80kbps, 화면은 모두 30fps다.

| 설정 | 코덱 | 해상도 | 영상 비트레이트 | 컨테이너 | 3분 크기 |
| --- | --- | --- | --- | --- | --- |
| 기본값(아무것도 주지 않음) | HEVC | 1080x1920 | 약 10.0Mbps | mov | 약 226MB(짐작) |
| `codec: 'avc1'` | H.264 High | 1080x1920 | 약 15.4Mbps | mov | 약 349MB(짐작) |
| `codec: 'avc1'`, 3.5Mbps | H.264 High | 1080x1920 | 약 3.6Mbps | mov | 약 83MB(짐작) |
| `videoQuality="720p"`, `codec: 'avc1'` | H.264 High | 720x1280 | 약 7.6Mbps | mov | 약 174MB(짐작) |
| `videoQuality="720p"`, `codec: 'avc1'`, 3.5Mbps | H.264 High | 720x1280 | 약 3.5Mbps | mov | 81.3MB(실제 3분 0초) |
| 위 설정을 앱에서 mp4로 옮김 | H.264 High | 720p 세로(회전 정보) | 약 3.4Mbps | mp4(`mp42`) | 78.8MB(실제 3분 0초) |

- mp4로 옮기는 데 iPhone에서 0.93초가 걸렸다(3분 파일, 개발용 녹화 화면에서 잼). moov가 파일 맨 앞에 있어(`shouldOptimizeForNetworkUse`) 내려받는 중에도 재생을 시작할 수 있다.
- 마지막 파일은 픽셀이 가로(1280x720)로 저장되고 -90도 회전 정보가 붙어 있었다. 그 앞의 mov는 픽셀 자체가 세로(720x1280)였다. 같은 설정에서 왜 달라졌는지는 확인하지 못했다. 재생기는 회전 정보를 따라 세로로 보여 주므로 화면에서는 같다(판단). 서버가 720p인지 볼 때는 짧은 변으로 봐야 한다(남은 일).
- 기기 글자 배율: 기기의 "더 큰 텍스트"를 끝까지 올리고 크게 단계에서 컴포넌트 미리보기를 보니, 글자와 단추가 잘리거나 겹치는 곳이 없었다. 다만 iOS가 한글을 글자 단위로 줄바꿈해 "이야 / 기"처럼 단어가 갈라져, AppText에 `lineBreakStrategyIOS="hangul-word"`를 주어 고쳤다(정한 것).

## PR 2-1: E2E 시간 줄이기

2026-12-09에 병합할 때 E2E를 기다리지 않고, 앱이 실제로 실행하는 코드가 바뀐 PR에서만 돌리기로 했다. 이것으로 기다리는 일과 도는 횟수는 줄었지만 한 번 도는 시간은 그대로였다. PR 3부터 서버가 필요한 흐름이 늘어나므로 그 전에 한 번의 시간을 줄인다(2026-12-10 사용자 결정).

어디에 시간이 드는지는 #41 병합 뒤 main 실행(a8ceabc)의 로그로 나눴다.

| 단계 | Android (14분) | iOS (29분 30초) |
| --- | --- | --- |
| 의존성과 Maestro 설치 | 35초 | 40초 |
| 출시용 빌드 | 11분 10초. Gradle 준비 1분 30초, 나머지는 C++(CMake)와 Kotlin 컴파일 | 19분 40초. pod 설치 1분 30초, xcodebuild 시작 2분, 나머지는 react-native-screens, reanimated, worklets, Expo 모듈의 C++·Objective-C·Swift 컴파일 |
| 시뮬레이터·에뮬레이터 켜기와 설치 | 흐름 단계에 포함 | 2분 40초. #40 병합 뒤 main 실행에서는 9분 40초 |
| 흐름 | 2분 (에뮬레이터 켜기 포함) | 6분 |

#40 병합 뒤 main 실행(9387b8f)의 iOS는 흐름을 시작하기 전에 "iOS driver not ready in time"으로 실패했다. 시뮬레이터 준비에 9분 40초가 걸린 실행이었고, 앱 문제가 아니라 Maestro가 시뮬레이터에 붙지 못한 것이다. 다음 main 실행은 통과했다.

```txt
CI 작업 시작
  -> fingerprint 계산 (네이티브 패키지와 버전, 로컬 모듈의 네이티브 코드, app.json 설정)
  -> 캐시에 같은 fingerprint의 빌드가 있는가
       있음: 보관한 앱에 JS 번들만 새로 만들어 넣는다
       없음: 지금처럼 전체 출시용 빌드를 하고, 결과를 캐시에 둔다
  -> 설치하고 Maestro 흐름
```

- 네이티브 빌드 재사용: 네이티브 코드가 그대로인지는 Expo fingerprint(`@expo/fingerprint` 0.22.0, `fingerprint:generate --platform`)로 본다. 이 앱에서 해시에 들어가는 것은 네이티브 패키지와 버전, 로컬 모듈의 `ios` 폴더, app.json 설정, `package.json`의 scripts다(로컬에서 출력으로 확인). 생성 폴더 `ios`는 `.gitignore`에 있어 있든 없든 해시가 같았다. 캐시 키에는 fingerprint와 함께 Xcode 버전과 빌드 스크립트의 해시를 넣는다. 빌드 방법이 바뀌면 다시 빌드해야 하기 때문이다.
- iOS에서 JS만 바꾸기: Xcode의 번들 단계는 Expo가 정한 값 세 개(진입 파일, Expo CLI 경로, `export:embed`)를 넘겨 `react-native-xcode.sh`를 부르고, 이 스크립트가 번들을 만든 뒤 hermesc로 바이트코드(`main.jsbundle`)를 만든다. 재사용할 때 이 스크립트를 같은 값으로 직접 부른다. hermesc는 Pods의 hermes-engine 것과 npm의 hermes-compiler 것이 서로 다른 파일이고, 스크립트 주석이 CocoaPods 빌드는 Pods의 것을 써야 한다고 해서 빌드에 쓴 hermesc를 앱과 함께 보관한다.
- Android에서 JS만 바꾸기: JS 번들은 APK의 `assets/index.android.bundle`에 압축하지 않고 들어가지만, 이미지와 글꼴은 리소스로 컴파일되어 이름까지 줄여진다(`res/HH.otf`). 그래서 재사용할 때 Gradle의 번들 작업만 돌려 새 번들과 리소스를 만들고, 리소스가 보관한 것과 같을 때만 APK의 번들 파일을 바꾸고 다시 정렬하고 서명한다. 리소스가 다르면(이미지나 글꼴을 더하거나 바꿈) 전체 빌드한다.
- Maestro의 iOS 드라이버 시작 시간 제한을 늘린다. 기본값은 iOS 120초, Android 15초다(Maestro 문서 "Run your first test with the Maestro CLI"의 Connection timeouts).
- 버린 방법: Expo의 repack 도구(`@expo/repack-app` 0.10.4)는 같은 일을 하지만 iOS 입력이 서명된 IPA이고(README), Expo 문서는 EAS Workflows의 작업으로 소개한다. 코드가 압축된 번들이라 시뮬레이터용 앱을 받는지 읽어 확인할 수도 없었다. ccache는 C/C++/Objective-C 컴파일만 캐시하고(Swift는 문서에 없음), React Native 문서가 CI에서는 깨끗한 빌드를 권한다("you will most likely not need ccache on CI", "Speeding up your Build phase").
- 확인: 로컬에서 전체 빌드와 재사용 빌드의 시간을 재고, 재사용한 앱이 바뀐 JS로 켜지는지 Maestro 흐름으로 본다. CI에서는 캐시가 없는 첫 실행과 캐시가 있는 다음 실행의 시간을 비교한다.

### PR 2-1 로컬 확인 (2026-12-10, Apple Silicon Mac)

| | iOS | Android (arm64-v8a) |
| --- | --- | --- |
| 전체 빌드(캐시 없음) | 5분 9초 | 5분 49초 |
| 재사용(JS만 바꿈) | 16초 | 27초(Gradle 데몬이 떠 있는 상태) |
| 보관하는 빌드 크기 | 96MB | 39MB |

- 홈 문구를 임시로 바꿔 재사용 빌드한 앱을 시뮬레이터(iPhone 17 Pro, iOS 26.5)와 에뮬레이터(API 34)에 설치했고, 바뀐 문구가 Maestro 흐름에서 보였다.
- 문구를 되돌려 재사용 빌드하면, iOS 앱은 전체 빌드한 앱과 폴더 전체가 바이트 단위로 같았다. Android APK는 다시 서명하므로 파일은 다르지만 안의 모든 항목(META-INF 포함)의 CRC가 같았다.
- 처음에는 apksigner 기본값으로 서명해 v1 서명 파일과 v3 서명이 더 붙었다. 원래 APK는 v2 서명만 있어(`apksigner verify -v`) v2만 쓰도록 고쳤다.
- CI에서 걸리는 시간은 PR을 올린 뒤 잰다.

### PR 2-1 CI 확인 (2026-12-10~11)

PR #42에서 세 번 돌렸다. 첫 실행은 캐시가 없었고, iOS 시뮬레이터를 작업 시작 때 켜서 빌드와 동시에 부팅하게 했었다. 두 번째는 시뮬레이터를 빌드 뒤에 켜도록 되돌린 커밋(7ce3887)이고, 세 번째는 그 실행을 다시 돌린 것이다. 비교 기준은 #41 병합 뒤 main 실행(a8ceabc)이다. 괄호 안은 출시용 빌드 단계의 시간이다.

| 실행 | Android 작업 | iOS 작업 |
| --- | --- | --- |
| main a8ceabc (재사용 없음) | 14분 (11분 10초) | 29분 30초 (19분 40초) |
| 첫 실행 (캐시 없음, 시뮬레이터 동시 켜기) | 12분 20초 (9분 35초, 전체 빌드하고 캐시 저장) | 53분 57초에 실패 (45분 51초 뒤 실패, 캐시 저장 안 함) |
| 두 번째 | 6분 20초 (3분 22초, 재사용) | 37분 54초 (26분 53초, 전체 빌드하고 캐시 저장) |
| 세 번째 | 5분 55초 (3분 11초, 재사용) | 9분 44초 (21초, 재사용) |

재사용한 실행은 모두 빌드 로그에 "네이티브 빌드를 다시 쓰고 JS만 새로 넣었다"가 찍혔고 흐름을 통과했다. 보관한 빌드는 압축해서 iOS 27.5MB, Android 20.6MB였다. PR에서 저장한 캐시는 그 PR에서만 복원되므로, 병합 뒤 main의 첫 실행은 전체 빌드를 하고 main용 캐시를 저장한다.

캐시를 쓴 iOS 작업 9분 44초 가운데 시뮬레이터 켜기와 설치가 3분 4초, 흐름 단계가 4분 29초다. 흐름 단계 안에서 흐름 자체는 1분 24초였다. Android 재사용 3분 11초는 대부분 Gradle 준비에 든다. 첫 재사용 실행의 로그에서 Gradle 내려받기와 데몬 시작이 약 1분, Gradle 플러그인 컴파일이 약 1분, 프로젝트 설정이 약 50초였고, JS 번들 작업은 16초였다. 두 작업은 동시에 돌아 PR이 기다리는 시간은 iOS가 정하므로, Android를 더 줄이는 작업은 하지 않는다(판단).

첫 실행의 iOS 빌드는 "`ExpoModulesMacros scan-modules` timed out after 5000 ms" 경고 뒤 "Scanning for @ExpoModule classes didn't complete" 오류로 끝났다. expo-modules-autolinking 58.1.0은 이 스캔을 5초 제한으로 부른다(`moduleScanner.ts`의 `scanModules(roots, { timeout: 5000 })`). 시뮬레이터를 켠 뒤의 단계는 모두 main 실행보다 크게 느렸다. setup-node는 1초에서 2분 7초로, 의존성 설치는 28초에서 3분 19초로, Maestro 설치는 10초에서 1분 8초로 늘었고, 출시용 빌드는 main의 19분 40초보다 두 배 넘게 걸린 뒤 실패했다. 시뮬레이터 부팅이 빌드와 실행기 자원을 나눠 쓴 탓으로 보고(판단, 시뮬레이터가 쓴 CPU는 재지 않았다) 시뮬레이터는 예전처럼 빌드가 끝난 뒤 켜도록 되돌렸다. 되돌린 두 번째 실행의 전체 빌드(26분 53초)도 main보다 7분쯤 길었지만 실패하지 않았다. 이 스캔 제한은 호출부에 값이 고정되어 있어, 실행기가 느린 날에는 시뮬레이터 없이도 걸릴 수 있다(판단). 전체 빌드는 네이티브 코드가 바뀐 PR과 main의 첫 실행에서만 한다.

병합 전 마지막 실행(62bdf5b, 2026-12-11)은 세 번째 실행과 비교해 문서만 바뀌었다. Android는 6분 8초에 통과했고, iOS는 빌드를 재사용한 뒤 앱을 켜는 단계에서 실패했다. Maestro 기록에는 XCTest의 "Timed out while evaluating UI query"와 "DeviceUnreachableException: Device became unreachable during deviceInfo"가 남았다. 앱 코드가 같은 직전 실행은 통과했으므로 시뮬레이터 쪽 흔들림으로 본다(판단). 이 실패를 보고 E2E를 어디서 기다릴지 다시 정했다(아래 "PR 2-2").

#42 병합 뒤 main의 첫 실행(41d1095)은 main용 캐시가 없어 두 플랫폼 모두 전체 빌드를 하고 캐시를 저장했으며, 흐름을 통과했다. Android 작업은 12분 39초(출시용 빌드 10분 4초), iOS 작업은 39분 26초(출시용 빌드 24분 35초, 시뮬레이터 켜기와 설치 10분 2초, 흐름 단계 3분 11초)였다.

## PR 2-2: E2E 배치

필수가 아닌 E2E는 병합을 막지 않고, 결과를 보고 고치는 일이 사람의 습관에 달려 있었다. 2026-12-11에 Android E2E를 PR의 필수 검사로 올리고, iOS E2E는 main에 병합된 커밋과 수동 실행에서 돌려 테스트 배포할 커밋을 가리기로 했다(사용자 결정). 비교한 후보와 결정할 때까지의 실행 기록(Android 11번 모두 통과, iOS 11번 중 4번 실패)은 [ADR 0022](../adr/0022-app-e2e-required-checks.md)에 있다.

```txt
PR: e2e-changes -> e2e-android (필수 검사, 앱이 바뀌지 않으면 건너뜀)
    e2e-ios는 건너뜀
main에 병합된 커밋, 수동 실행: e2e-android, e2e-ios
    main 실행이 PR이 복원할 빌드 캐시를 만든다
테스트 배포(workflow를 만들 때): 그 커밋의 e2e-ios가 통과해야 배포
```

- `e2e.yml`: `e2e-ios`의 실행 조건에 PR이 아닐 것을 더한다. Android는 그대로 모든 PR과 main push에서 돈다.
- 저장소 ruleset "main 필수 검사"에 `e2e-changes`와 `e2e-android`를 넣는다. `e2e-changes`도 넣어야 한다. `needs`로 이어진 작업은 앞 작업이 실패하면 건너뛰어지고, 건너뛴 작업은 필수 검사여도 병합을 막지 않기 때문이다(GitHub 문서 "Workflow syntax for GitHub Actions", "Using conditions to control job execution"). ruleset은 이 PR을 병합하기 전에 사용자 확인을 받고 바꾼다.
- pr-merge 스킬의 필수 검사 목록에 두 검사를 더한다. 자동 병합(`gh pr merge --auto`)이 Android E2E까지 기다린다.
- 확인: 이 PR에서 `e2e-ios`는 건너뛰고 `e2e-android`는 도는지, ruleset을 바꾼 뒤 이 PR의 병합 조건에 두 검사가 들어가는지 본다. 병합한 뒤 main 실행에서 `e2e-ios`가 도는지 본다.
- 2026-12-11 결과: #43에서 `e2e-ios`는 건너뛰었고 `e2e-android`는 돌았다. `e2e-android`는 main 실행(41d1095)이 저장한 캐시를 복원해 빌드를 재사용했고(로그의 "네이티브 빌드를 다시 쓰고 JS만 새로 넣었다"), 5분 38초(출시용 빌드 2분 51초)에 통과했다. PR이 main의 캐시를 복원하는 것을 이 실행으로 처음 확인했다.
- 병합 뒤 main 실행(6d0090c)에서 e2e-ios가 돌아 빌드를 재사용하고 16분 18초에 통과했다. e2e-android는 5분 42초에 통과했다.

## PR 3-1: 로그인과 화면 이동 기반

로그아웃 상태로 앱을 켜면 시작 화면(화면 A-01)과 로그인 화면(화면 A-02)이 보이고, 로그인 상태면 홈이 보이게 화면을 나눈다. 로그인하면 계정의 화면 크기 단계를 적용하고, 로그인한 이메일을 기기에 기억한다. 서버가 필요한 첫 E2E 흐름(로그인)을 Android에서 API 서버와 DB를 띄워 돌린다.

```txt
앱 시작
  -> 글꼴을 불러오고 SecureStore에서 refresh token을 읽는 동안 시작 화면(splash)을 그대로 둔다
  -> 로그인 상태(useSession().status)로 Expo Router의 화면 묶음을 고른다 (Stack.Protected)
       로그아웃: welcome (화면 A-01) -> login (화면 A-02)
       로그인: (app) 묶음. 지금은 임시 홈 하나. 탭(홈, 보관함, 가족, 내 정보)은 화면 PR에서 이 묶음 안에 만든다
로그인 단추
  -> POST /auth/login -> startSession (refresh token은 SecureStore, access token은 메모리)
  -> 입력한 이메일을 기기에 기억한다 (AsyncStorage woorizip.lastEmail)
  -> GET /me -> 계정의 화면 크기 단계를 적용하고 기기에 저장한다 (A-76의 일부)
  -> 로그인 상태로 바뀌면 Stack.Protected가 로그아웃 화면을 막고 홈으로 옮긴다
로그인 상태가 끝나면
  -> 사용자가 로그아웃: 시작 화면
  -> 서버가 refresh token을 거부 (공통 HTTP 계층이 세션을 끝냄): 로그인 화면과 "다시 로그인해 주세요" 알림 (ADR 0009)
```

```txt
서버를 띄우는 Android E2E (로컬과 CI가 같은 순서)
  PostgreSQL: 로컬은 docker compose, CI는 서비스 컨테이너
  API 서버: local 프로필, 8080 포트, 로그를 파일로 남긴다
  e2e/create-account.js: 가입 API로 E2E 계정을 만든다 (인증 코드는 서버 로그의 가짜 메일에서 읽는다)
  출시용 빌드: EXPO_PUBLIC_API_URL=http://10.0.2.2:8080, 평문 http는 E2E 빌드에서만 허용한다
  Maestro: e2e/flows (서버 없이, iOS와 Android) + e2e/server-flows (서버가 필요함, Android만)
```

- 화면 나누기: Expo Router 문서 "Authentication"의 방법대로 `Stack.Protected`의 `guard`로 나눈다. 로그인 상태가 바뀌어 지금 화면이 막히면 묶음의 `redirectTo`로 옮겨진다. 로그인하면 홈, 사용자가 로그아웃하면 시작 화면, 서버가 refresh token을 거부해 세션이 끝나면 로그인 화면이다(ADR 0009 "재발급이 실패하면 로그인 화면으로 보낸다"). 만료로 로그인 화면에 오면 그 아래에 시작 화면이 없어 뒤로 가기 단추가 보이지 않는다(2026-12-12 화면 테스트에서 확인). 시작 화면에는 시작하기 단추뿐이고 가입 단추는 PR 3-2에서 로그인 화면에 생기므로 그대로 둔다(사용자 결정, 2026-12-13). `redirectTo`는 Expo Router 안내 문서 본문에는 없고, 설치된 expo-router 58.0.35의 타입 정의(`build/views/Protected.d.ts`)에 "Where to redirect when `guard` is false. Defaults to the containing navigator's anchor."로 있다. 화면마다 로그인 여부를 보고 이동시키는 코드를 두지 않는다. SecureStore를 읽는 동안은 시작 화면(splash)을 그대로 둔다(같은 문서: "keep the splash screen visible until authentication loads").
- 가족 유무로 나누기: user-flows A 흐름은 로그인한 뒤 가족이 있으면 홈, 없으면 가족 연결로 간다. 가족 연결 화면(화면 A-07)은 PR 4에서 만들므로, 이번에는 가족 유무와 관계없이 임시 홈으로 보낸다(사용자 결정, 2026-12-13).
- 시작 화면(화면 A-01): 로고 자리에 서비스 이름 글자를 두고, 소개 문구와 시작하기 단추를 둔다. 앱 아이콘 그림은 아직 Expo 기본 그림이라 쓰지 않는다(판단). 앱 아이콘과 로고는 바로 다음 PR 3-1a에서 만든다(2026-12-13 사용자 제안).
- 로그인 화면(화면 A-02): 이메일, 비밀번호, 로그인 단추. user-flows 5장의 주요 행동에 있는 이메일 가입과 비밀번호 찾기 단추는 그 화면을 만드는 PR 3-2, 3-3에서 화면과 함께 넣는다(사용자 결정, 2026-12-13). 아직 없는 화면으로 가는 단추를 두면 눌러도 아무 일이 없거나 "준비 중" 안내가 생기고, 테스트가 곧 지울 동작을 확인하게 된다. 자리는 로그인 단추 아래의 보조 단추 두 개로 정해 두고, 이름은 user-flows B 흐름의 "비밀번호를 잊었어요"를 쓴다.
- 입력 검사: 앱은 빈 칸과 `@`가 없는 이메일만 막고 나머지는 서버에 맡긴다. 오류는 로그인 단추 위에 문구로 보여 주고, 나타날 때 `AccessibilityInfo.announceForAccessibility`로 화면 읽기 프로그램에 읽어 달라고 요청한다(React Native 문서: "Post a string to be announced by the screen reader."). 저장소의 Toast와 같은 방식이고, 문구에는 `accessibilityRole="alert"`와 `accessibilityLiveRegion="polite"`도 둔다. 처음에는 `accessibilityRole="alert"`만 두고 "화면 읽기 프로그램이 바로 읽는다"고 적었는데, React Native 문서는 `alert`를 중요한 글이 있는 요소로만 설명해 나타날 때 읽어 준다는 근거가 없었다(리뷰 지적). 실기기의 TalkBack과 VoiceOver로 들어 보지는 않았다. 문구는 오류 표(packages/core)를 쓴다. 로그인 실패(`LOGIN_FAILED`)는 이메일이 없을 때와 비밀번호가 틀렸을 때 같다(A-47).
- 잠긴 시간: 서버는 `LOGIN_LOCKED`, `INVITE_CODE_LOCKED`, `RETAKE_LIMIT_EXCEEDED`에 `Retry-After`(초)를 준다(`ApiException.retryAfter`). `ApiError`가 이 값을 읽게 하고, 오류 표가 잠긴 코드의 "잠시 뒤에"를 "30초 뒤에", "2분 뒤에"처럼 바꾼다. 60초 이상은 분으로 올림한다(사용자 결정, 2026-12-13). auth.md의 정한 것(2026-11-26)이 이 표시를 위해 남은 시간을 주기로 했었다.
- 오프라인: TanStack Query의 기본 network mode(`online`)는 기기가 오프라인이면 요청을 보내지 않고 멈춰 둔다(TanStack Query v5 문서 "Network Mode": "Queries and Mutations will not fire unless you have network connection."). 앱은 expo-network의 연결 상태를 `onlineManager`에 이어 두어서(`query-client.ts`의 `connectQueryManagers`), 처음 구현에서는 오프라인이면 로그인 단추가 오류 없이 계속 돌았고 연결되면 멈춘 로그인이 저절로 나갔다(리뷰가 재현). 로그인 요청은 `networkMode: 'always'`로 둔다. 같은 문서가 `always`는 "will always fetch and ignore the online / offline state"이고 실패하면 오류 상태가 된다고 설명한다. 그래서 오프라인이면 바로 연결 오류 문구("인터넷 연결을 확인하고 다시 시도해 주세요.")가 보이고 단추를 다시 누를 수 있다(사용자 결정, 2026-12-13). `isPaused`일 때 안내를 보여 주는 방법은 연결되면 사용자가 모르는 사이에 로그인이 나가고, 기다리는 동안 단추가 막혀 있어 고르지 않았다. 문서가 `always`의 쓰임으로 드는 예는 네트워크가 필요 없는 요청(AsyncStorage 읽기 등)이라, 로그인에 쓰는 것은 문서의 예와 다르다. 다른 변경 요청의 기본값을 어떻게 둘지는 그 요청을 만드는 PR에서 정한다.
- 로그인 중 계정 불러오기(`session.tsx`의 `fetchQuery`): 실패해도 되는 단계라 로그인을 늦추지 않는다. `retry: false`와 `networkMode: 'always'`를 준다. 앱 QueryClient의 기본(서버 오류와 연결 실패는 두 번 더, 1초와 2초 뒤)대로 두면 `/me`가 503일 때 로그인 화면을 떠나기까지 3초가 걸렸다(리뷰가 가짜 시계로 잰 값).
- 계정을 두 번 부르지 않기: 처음 구현은 로그인 한 번에 `/me`를 두 번 불렀다. 세션이 한 번, 홈의 `useMyAccount`가 열리며 한 번 더(staleTime 기본값 0). 홈의 계정 쿼리에 `staleTime` 30초를 둬 세션이 불러온 결과를 다시 쓴다(사용자 결정, 2026-12-13). 계정은 내 정보에서 바꿀 때만 바뀌고 그 화면(PR 8)이 바꾼 뒤 다시 불러오게 하면 되므로, 30초 동안 다시 부르지 않아도 틀린 값을 보여 줄 일이 없다고 봤다. 주석만 고치는 방법은 요청이 한 번 더 가는 것이 그대로라 고르지 않았다.
- 로그인하는 사이에 세션이 끝나는 경우: `/me`가 401이고 재발급도 거부되면 공통 HTTP 계층이 세션을 끝낸다. 처음 구현은 그 뒤에 `signIn`이 로그인 상태로 덮어써, 토큰 없이 홈에 남았다(리뷰가 재현). 세션이 끝날 때마다 번호를 올리고, `signIn`은 시작할 때와 번호가 다르면 로그인 상태로 바꾸지 않는다. 로그인 화면에 남고 "로그인이 끝났어요. 다시 로그인해 주세요." 알림이 보인다.
- 두 번 보내기: 로그인 단추는 요청 중에 막히지만 비밀번호 칸의 키보드 이동 키는 막히지 않아 `/auth/login`이 두 번 갈 수 있었다(리뷰가 재현). 화면이 다시 그려지기 전에 두 번 눌릴 수도 있어 `isPending` 대신 ref로 막는다.
- 만료된 세션으로 앱을 켜면: 저장소에 refresh token이 있으면 서버에 묻지 않고 로그인 상태로 시작해 홈이 잠깐 그려진 뒤 로그인 화면으로 간다. Expo Router 문서 "Authentication"의 예도 저장소 값만 읽고 시작한다. 시작 화면(splash)을 걷기 전에 재발급을 한 번 해 볼지는 정하지 않았다(남은 일).
- 이메일 기억: auth.md 남은 일의 "앱이 한 번 로그인한 기기에서 이메일을 기억해 로그인과 비밀번호 찾기 화면에 미리 채운다"를 여기서 한다. 세션을 시작할 때(로그인, PR 3-2의 가입) 이메일을 AsyncStorage(`woorizip.lastEmail`)에 두고, 로그인 화면을 열 때 채운다. 로그아웃해도 지우지 않는다. 이메일을 잊은 사용자를 돕는 것이 목적이기 때문이다. 회원 탈퇴 때 지우는 것은 탈퇴 화면(PR 8)에서 한다. SecureStore가 아니라 AsyncStorage에 두는 것은, 이메일만으로는 로그인할 수 없고 화면 크기 단계와 같은 곳에 두면 되기 때문이다(사용자 결정, 2026-12-13). 비밀번호는 저장하지 않는다.
- 계정의 화면 크기: `GET /me`가 `screenSize`(`SMALL`, `MEDIUM`, `LARGE`, 필수 필드)를 준다(`MyAccountService.MyAccount`). 세션을 시작할 때 한 번 불러 단계를 적용하고 기기에 저장한 뒤 로그인 상태로 바꾼다. 홈이 처음부터 계정의 단계로 그려진다. `/me`가 실패하면 기기의 단계를 그대로 두고 로그인은 진행한다(사용자 결정, 2026-12-13). 앱을 다시 켤 때는 기기에 저장된 단계를 쓴다(ADR 0015 "로그인 전 화면은 기기에 저장된 단계"). A-76("다른 기기에서 로그인하면 마지막으로 고른 단계가 적용된다")은 고른 단계를 계정에 저장하는 일(PR 8의 서버 API와 내 정보 화면)이 있어야 성립하므로 이번에는 `미구현`으로 둔다.
- 임시 홈: 로그인을 확인할 수 있게 별명과 지금 화면 크기 단계를 보여 주고, 로그아웃 단추를 둔다. 로그아웃의 원래 자리는 내 정보 > 계정(화면 M-07, PR 8)이다. 홈은 PR 5에서 바뀐다(사용자 결정, 2026-12-13). E2E는 로그아웃한 뒤 로그인 화면에 이메일이 채워지는지까지 본다.
- 개발용 화면 단추(컴포넌트 미리보기, 녹화 형식 확인)는 서버 없이도 열 수 있게 시작 화면에도 둔다. 지금처럼 개발 빌드에서만 보인다.
- 평문 http: 에뮬레이터는 `http://10.0.2.2:8080`으로 컴퓨터의 API 서버에 닿는다(남은 일의 2026-12-10 확인). Android 9 이상은 평문 http가 기본으로 꺼져 있다(Expo 문서 "BuildProperties"의 `usesCleartextTraffic`: "For Android 9 and above, the default platform-specific value is `false`"). expo-build-properties의 `android.usesCleartextTraffic`으로 켜되, `app.config.js`가 `E2E_ALLOW_CLEARTEXT=1`일 때만 이 플러그인을 더한다. Expo 문서 "Configuration"은 `app.config.js`가 app.json을 받아(`({ config })`) 환경 변수로 설정을 바꾸는 방법을 보여 준다. `e2e/build.sh`와 `e2e/native-key.sh`가 Android일 때 이 값을 켜서, 네이티브 빌드 키도 이 설정을 포함해 계산된다.
  - 버린 방법: 항상 켜기는 운영 빌드도 평문 http를 허용한다. 네트워크 보안 설정 파일로 `10.0.2.2`만 허용하는 방법은 더 좁지만 expo-build-properties에 그 옵션이 없어 config plugin을 직접 써야 한다. E2E 빌드에서만 켜므로 `usesCleartextTraffic`으로 충분하다고 본다(사용자 결정, 2026-12-13).
- 서버가 필요한 흐름 나누기: 서버 없는 흐름은 `e2e/flows`에, 서버가 필요한 흐름은 옆 폴더 `e2e/server-flows`에 둔다. iOS는 지금처럼 `maestro test e2e/flows`, Android는 `maestro test e2e/flows e2e/server-flows`로 돌린다. `maestro test`는 폴더를 여러 개 받는다(`--help`의 `<flowFiles>...`). 태그(`--exclude-tags`)는 명령에서 태그를 빠뜨리면 서버 없는 iOS에서도 서버 흐름이 돌지만, 폴더로 나누면 기본 명령이 서버 없이 안전하다(판단).
  - 처음에는 하위 폴더 `e2e/flows/server`에 두었다. 폴더 하나만 주면 Maestro는 하위 폴더의 흐름을 건너뛰어(Maestro 문서 "Tags": "ignores subfolders to prevent accidental execution of nested or utility Flows") `maestro test e2e/flows`는 서버 흐름을 돌리지 않았다. 그런데 `maestro test e2e/flows e2e/flows/server`로 두 폴더를 함께 주자 로그인 흐름이 두 번 돌았다(2026-12-12 로컬, Maestro 2.13.0). Maestro는 준 폴더를 깊이 제한 없이 훑고(`Files.walk`), 기본 glob `*`를 준 폴더마다 앞에 붙인 뒤 어느 하나에라도 맞으면 남긴다(maestro 저장소 main 브랜치의 `WorkspaceExecutionPlanner.kt`, `buildMatchers`). 그래서 `e2e/flows`를 훑다 찾은 `server/login.yaml`이 `e2e/flows/server/*`에 맞았다. 옆 폴더로 옮긴 뒤에는 흐름마다 한 번씩 돌았다.
- E2E 계정: 저장소에 개발용 예시 데이터 명령은 없다(apps/api와 README 검색). 가입 API를 차례로 부르는 스크립트(`e2e/create-account.js`)를 둔다. 응답 JSON을 읽어야 해서 셸 대신 Node로 쓴다(판단). 인증 코드는 local 프로필의 가짜 메일 발송(`FakeMailGateway`)이 로그에 쓰는 "가짜 메일 발송" 본문에서 읽는다. 이미 그 계정으로 로그인되면 만들지 않아 로컬에서 여러 번 돌릴 수 있다. DB에 직접 넣는 방법은 BCrypt 해시와 동의 기록을 따로 만들어야 하고 표가 바뀌면 같이 고쳐야 해서 쓰지 않는다. 계정 화면 크기는 크게로 만든다. 기본(보통)과 달라야 로그인할 때 적용됐는지 E2E에서 보인다.
- E2E 계정의 이메일, 비밀번호, 별명은 `MAESTRO_E2E_EMAIL`, `MAESTRO_E2E_PASSWORD`, `MAESTRO_E2E_NICKNAME` 환경 변수로 스크립트와 흐름이 함께 읽는다. Maestro는 `MAESTRO_`로 시작하는 셸 환경 변수를 흐름에서 쓸 수 있게 한다(Maestro 문서 "Parameters and constants"). 테스트용 값이라 비밀값이 아니다.
- CI(`e2e-android`): PostgreSQL 서비스 컨테이너(`infra/docker-compose.yml`과 같은 이미지 `pgvector/pgvector:pg17`와 접속 값), JDK 25(API 서버)와 JDK 17(Android 빌드)을 함께 설치한다. setup-java는 마지막에 설치한 JDK가 기본이 되고 다른 JDK는 `JAVA_HOME_<major>_<arch>`로 찾는다(setup-java 문서 "Advanced usage": "When installing multiple JDKs, the last one installed becomes the default"). Gradle은 api.yml처럼 `gradle/actions/setup-gradle`로 준비한다.
  - 순서: 출시용 빌드와 캐시 저장이 끝난 뒤 API 서버를 jar로 만들어 local 프로필로 켜 두고(`nohup ... &`, 로그는 `$RUNNER_TEMP/api.log`), 에뮬레이터 단계에서 `node e2e/create-account.js`, APK 설치, `maestro test e2e/flows e2e/server-flows`를 차례로 돌린다. 스크립트가 서버가 뜰 때까지(최대 180초) 기다리므로 에뮬레이터가 켜지는 동안 서버가 뜬다. 에뮬레이터 단계의 `script`는 줄마다 따로 실행되므로(android-emulator-runner의 `script-parser.ts`가 줄로 나눔) 여러 줄의 셸 문법은 스크립트 파일에 둔다. 실패하면 Maestro 기록과 함께 서버 로그를 올린다.
  - 앞 단계에서 백그라운드로 켠 서버가 다음 단계까지 살아 있는 것은 CI에서 확인하지 못했다(판단). PR을 올린 뒤 첫 실행에서 본다. 2026-12-13 첫 실행부터 살아 있었다(아래 "PR 3-1 CI 시간").
  - 앱 주소는 작업마다 둔다. Android는 `http://10.0.2.2:8080`, 서버 없이 도는 iOS는 지금처럼 `http://localhost:8080`이다.
  - 변경 확인(`e2e-changes`)이 앱(`app`)과 서버(`server`)를 따로 본다. `app`은 지금까지의 경로 조건 그대로이고, `server`는 `apps/api/`에서 테스트 코드(`apps/api/src/test/`)를 뺀 파일이다. Android E2E가 서버를 띄워 부르므로 서버 코드도 이제 E2E가 실제로 실행하는 코드다(2026-12-09 사용자 결정의 기준). Android E2E는 둘 중 하나가 바뀌면 돌고, 서버 흐름을 돌리지 않는 iOS E2E는 `app`일 때만 돈다(사용자 결정, 2026-12-13, [ADR 0023](../adr/0023-e2e-on-server-changes.md)). 서버만 바꾼 PR도 Android E2E(서버 없이 빌드를 재사용했을 때 6분 안팎)를 기다린다.
    - 처음에는 출력 하나(`mobile`)에 `apps/api/`를 더했다. 리뷰가 두 가지를 지적했다. 채택된 ADR 0021, 0022의 경로 조건을 바꾸는 것이라 새 ADR이 필요하고, 서버만 바뀐 main 커밋에서 iOS E2E도 돈다는 것이다. 그래서 ADR 0023을 쓰고 출력을 나눴다.
    - 확인: 워크플로의 변경 확인 스크립트를 그대로 뽑아 임시 저장소에서 예시 12가지로 돌렸고, 모두 기대한 값이 나왔다. 앱 화면, 서버 코드, 서버 빌드 설정, 서버 DB 마이그레이션, 서버 테스트만, 문서만, 앱 테스트만, 명세가 바뀐 서버 PR(클라이언트와 서버), E2E 워크플로, 서버 흐름 파일, 수동 실행, 비교할 커밋이 없을 때다.
- 확인:
  - 단위·화면 테스트: 로그아웃 상태면 시작 화면, 시작하기를 누르면 로그인 화면, 로그인하면 홈, 로그아웃하면 시작 화면으로 가는지(expo-router의 `renderRouter`로 실제 화면 파일). 로그인 실패, 잠김(남은 시간), 연결 실패, 빈 칸 문구. 기억한 이메일 채우기. 로그인하면 계정의 단계가 적용되고 기기에 저장되는지.
  - 로컬 Android E2E: PostgreSQL과 API 서버를 띄워 로그인 흐름이 통과하는지, 흐름의 기대 문구를 바꾸면 실패하는지 본다.
  - 매니페스트: E2E 출시용 APK에는 `usesCleartextTraffic`이 켜지고, E2E가 아닌 출시용 APK에는 없는지(`aapt2 dump xmltree`).
  - 네이티브 빌드 키: `E2E_ALLOW_CLEARTEXT`에 따라 Android 키가 바뀌는지.
  - iOS 시뮬레이터에서 서버 없는 흐름이 도는지.
  - CI는 PR을 올린 뒤 본다.

### PR 3-1 로컬 확인 (2026-12-12, Apple Silicon Mac)

```txt
docker compose의 PostgreSQL + API 서버 jar (local 프로필, 로그는 파일)
  -> node e2e/create-account.js        처음 1.3초에 계정을 만들고, 다시 돌리면 0.2초에 "이미 있다"
  -> sh e2e/build.sh android           EXPO_PUBLIC_API_URL=http://10.0.2.2:8080, arm64-v8a, 전체 빌드 3분 47초
  -> 에뮬레이터 woorizip-api34 (API 34, arm64)
  -> maestro test e2e/flows e2e/server-flows
       launch 8초, login 38초, 2개 통과
```

- 단위·화면 테스트: 앱과 공유 패키지 테스트 12개 묶음 75개가 통과했다. 네 패키지의 타입 검사, 린트, expo-doctor 20개 검사(온라인과 `EXPO_OFFLINE=1`)도 통과했다.
- 대상을 일부러 망가뜨리면 해당 테스트가 실패했다(`src/navigation`, `src/data` 테스트 13개 기준). 로그인할 때 계정 단계를 적용하지 않으면 2개, 이메일을 기억하지 않으면 2개, 로그아웃 묶음의 `redirectTo`를 빼면 9개, 로그인 화면이 기억한 이메일을 채우지 않으면 1개가 실패했다. 되돌리면 13개 모두 통과했다.
- 로컬 Android E2E: 위 순서대로 두 흐름이 통과했다. README의 명령대로 `gradlew bootRun`으로 켠 서버에서도 계정 만들기와 두 흐름이 통과했다(launch 8초, login 37초). `maestro test e2e/flows`만 주면 `launch` 하나만 돌았다. 흐름 파일을 복사해 기대값을 바꾸면(화면 크기 "크게"를 "보통"으로, 채워진 이메일을 다른 주소로, 빈 칸 문구를 다른 문구로) 그 assertion에서 실패했다.
- 매니페스트: E2E 출시용 APK에는 `usesCleartextTraffic=true`가 있고, `E2E_ALLOW_CLEARTEXT` 없이 만든 출시용 APK에는 이 속성이 없었다(`aapt2 dump xmltree --file AndroidManifest.xml`, build-tools 37.0.0). 속성이 없는 APK로 로그인 흐름을 돌리면 서버에 닿지 못하고 "인터넷 연결을 확인하고 다시 시도해 주세요."가 보였다. Android 출시용 빌드가 평문 http를 기본으로 막는 것을 실행으로 확인했다(남은 일의 2026-12-10 판단).
- 네이티브 빌드 키: Android fingerprint가 `E2E_ALLOW_CLEARTEXT` 없이 `fbc84a99…`, 켜면 `d4d859c4…`로 달라졌다. 달라진 항목은 Expo 설정(`expoConfig`)과, 플러그인이 붙을 때만 들어가는 expo-build-properties의 `package.json` 두 가지였다. `sh e2e/native-key.sh android`는 켠 쪽의 값(`android-d4d859c4…`)을 냈다. `npx expo config`로 이 값이 있을 때만 expo-build-properties 플러그인이 붙는 것도 확인했다.
- iOS: `sh e2e/build.sh ios`(4분 9초) 뒤 iPhone 17 Pro 시뮬레이터(iOS 26.5)에서 `maestro test e2e/flows`가 통과했다(`launch` 10초). 로그아웃 상태로 켜져 시작 화면과 로그인 화면이 보였다.
- 서버 주소: 셸에서 준 `EXPO_PUBLIC_API_URL`이 `apps/mobile/.env`의 값보다 앞선다. `.env`에 localhost를 두고 셸에서 `10.0.2.2`를 주면 Expo의 환경 변수 읽기(`@expo/env`의 `load`)가 셸 값을 그대로 두었다. 그래서 README의 E2E 명령은 `.env`를 고치지 않아도 된다.
- 처음 만든 E2E 계정 스크립트는 `process.env[name]`으로 값을 읽어 린트(`expo/no-dynamic-env-var`)에 걸렸다. 값을 하나씩 읽게 고쳤다.
- CI는 실행하지 않았다. `e2e.yml`은 YAML로 읽히는 것(Ruby `YAML.load_file`)과 변경 확인 조건을 예시 경로 10개에 적용한 결과만 보았다.

### PR 3-1 리뷰 반영 (2026-12-12)

독립 리뷰(브랜치 전체를 다른 사람이 읽고 임시 테스트로 재현)가 지적한 것을 고쳤다. 고친 내용은 위 PR 3-1 절의 해당 항목에 있다.

- 화면 이동 테스트(`src/navigation/__tests__/navigation-test.tsx`)에 9개를 더했다. 재발급 거부 뒤 로그인 화면, 만료 뒤 다시 로그인했다가 로그아웃하면 시작 화면, 로그인 한 번에 `/me` 한 번, 로그인 중 세션 만료, 오류 문구 읽어 달라는 요청, 오프라인에서 연결 안내, 오프라인으로 보여도 요청이 닿으면 로그인을 마침, 두 번 보내기, 앱 QueryClient에서 `/me` 실패 때 지연 없음이다.
- 고친 곳을 하나씩 되돌리면 해당 테스트가 실패했다. 만료 때 로그인 화면으로 보내지 않으면 2개, 로그인 요청의 `networkMode`를 빼면 2개, 계정 불러오기의 `networkMode`를 빼면 1개, 세션이 끝났는지 보지 않으면 1개, 계정 불러오기의 `retry: false`를 빼면 1개, 보내는 중 막기를 빼면 1개, 읽어 달라는 요청을 빼면 1개, 계정 쿼리의 `staleTime`을 빼면 1개가 실패했다. 되돌리면 모두 통과했다.
- 앱과 공유 패키지 테스트 12개 묶음 84개, 네 패키지의 타입 검사, 린트, expo-doctor 20개 검사(온라인과 `EXPO_OFFLINE=1`)가 통과했다.
- 로컬 Android E2E를 다시 돌렸다. 전체 빌드 129초 뒤 `maestro test e2e/flows e2e/server-flows`에서 launch 8초, login 40초로 두 흐름이 통과했다. iOS는 다시 돌리지 않았다.
- E2E 계정 스크립트는 주소가 localhost, 127.0.0.1, 10.0.2.2가 아니면 멈춘다. 다른 주소를 주면 요청 없이 멈추는 것을 확인했다.

### PR 3-1 첫 CI 실행의 Android E2E 실패 (2026-12-13~14)

PR #45의 첫 실행(2026-12-13)에서 e2e-android가 실패했다. 네이티브 빌드 10분 36초 뒤 E2E 단계에서 launch 흐름은 통과했고, login 흐름이 마지막 확인인 "곰돌이님, 반가워요."를 찾지 못했다. 검사는 다시 돌리지 않고 실패 기록(Maestro 기록, 서버 로그)으로 원인을 봤다.

- 실패 화면에는 "이메일 또는 비밀번호가 맞지 않아요."가 떠 있었고, 화면 구조 기록의 비밀번호 칸에는 16자가 들어 있었다. 맞는 비밀번호는 12자다. 흐름은 틀린 비밀번호로 오류 문구를 확인한 뒤 비밀번호 칸을 다시 눌러 `eraseText`로 지우고, 맞는 비밀번호를 쓰고, 로그인 단추를 눌렀다.
- CI 에뮬레이터 화면은 320x640이다(실패 스크린샷 크기, 입력칸 좌표로 본 밀도는 160). 로컬 에뮬레이터(1080x2400)를 `adb shell wm size 320x640`, `wm density 160`으로 맞추고 고치기 전 흐름을 돌리자 첫 로그인부터 실패했다. 키보드가 로그인 단추를 덮어 단추를 누른 자리가 키보드였다(스크린샷). CI에서 첫 시도가 통과한 것은 오류 문구가 뜨기 전이라 단추가 그만큼 위에 있었기 때문으로 본다(판단). 칸 지우기와 단추 덮임 가운데 어느 쪽이 CI 실패를 만들었는지는 가리지 못했다.
- 흐름을 바꿨다. 로그인은 키보드의 이동 키(Maestro `pressKey: Enter`, 비밀번호 칸의 `onSubmitEditing`)로 보내고, 맞는 비밀번호는 칸을 지우고 다시 쓰지 않고 뒤로 단추로 시작 화면에 갔다가 로그인 화면을 새로 열어 빈 칸에 넣는다. 로그인 단추 누르기와 이동 키 보내기는 화면 이동 테스트(`src/navigation/__tests__/navigation-test.tsx`)가 이미 확인한다.
- 처음에는 두 번째 시도를 앱을 처음 상태로 다시 켜서(`launchApp`의 `clearState`) 했다. 이 흐름을 원래 화면 크기로 돌리자 login 흐름 첫 단계의 `launchApp`에서 앱이 흰 화면에 멈췄다. 기기 로그에는 Android가 앞 실행의 작업을 치우면서 새로 띄운 앱 프로세스를 죽인 기록("Killing ... remove task", 10초 뒤 "failed to attach")이 있었고, 화면 밀도를 되돌린 직후였다. 앱 문제가 아니라 다시 켜기와 작업 정리가 겹친 것으로 보고(판단), 같은 경합에 한 번 더 노출되지 않게 두 번째 다시 켜기를 뒤로 단추로 바꿨다. 흐름 첫 단계의 `launchApp`은 고치기 전에도 있던 단계라 그대로 뒀다.
- 고친 흐름으로 로컬에서 `maestro test e2e/flows e2e/server-flows`를 원래 화면 크기에서 1번, CI 화면 크기에서 2번 돌려 모두 통과했다(launch 8~9초, login 41~43초). APK는 앱 코드가 마지막으로 바뀐 커밋(2026-12-12 01:17) 뒤에 만든 것을 다시 썼다.
- 작은 화면에서 키보드가 로그인 단추를 덮는 것은 사용자에게도 같다. 이동 키로 보낼 수 있지만, 로그인 화면 배치를 고치는 PR 3-1a에서 함께 본다(아래 남은 일).

### PR 3-1 CI 시간 (2026-12-13~14)

ADR 0023 후속 작업으로 서버를 띄운 Android E2E(`e2e-android` 작업)의 CI 시간을 적는다.

| 실행 | 출시용 빌드 | API 서버 켜기 | 에뮬레이터에서 E2E | 작업 전체 | 결과 |
| --- | --- | --- | --- | --- | --- |
| 첫 실행 (7bfbbd9, 2026-12-13) | 10분 36초 (네이티브 빌드 키가 바뀌어 전체 빌드) | 20초 | 3분 9초 | 15분 2초 | 실패 (위 절) |
| 흐름을 고친 뒤 (3d9a375, 2026-12-14) | 2분 33초 (빌드 재사용) | 17초 | 2분 59초 | 6분 36초 | 통과 |

- 두 번째 실행에서 흐름 2개가 1분 10초에 통과했다(launch 15초, login 55초).
- 서버 없이 빌드를 재사용하던 실행(PR 2-1, 5분 55초, 출시용 빌드 3분 11초)보다 작업 전체가 41초 길었다. 실행마다 출시용 빌드 시간이 달라 서버 때문에 늘어난 시간만 따로 가르지는 못했다.
- 앞 단계에서 `nohup ... &`로 켠 서버는 두 실행 모두 에뮬레이터 단계까지 살아 있었다. 첫 실행에서 계정 만들기 스크립트가 통과했고, 틀린 비밀번호 로그인에 서버의 거절 문구("이메일 또는 비밀번호가 맞지 않아요.")가 보였다. 두 번째 실행에서는 로그인까지 통과했다.

## 정한 것

| 날짜 | 내용 | 이유 |
| --- | --- | --- |
| 2026-12-06 | PR 순서는 기반, 녹화 형식 실기기 확인, 사용자 흐름 순이다(위 표) | 사용자 결정. ADR 0007이 녹화 형식을 구현 초기에 실기기로 확인하라고 했고(Android는 코덱 지정 옵션이 문서에 없음), 가장 불확실한 것을 먼저 확인한다 |
| 2026-12-06 | 앱은 단위·화면 테스트에 더해 E2E 자동화까지 0단계에 만든다. 도구는 PR 1에서 비교해 고른다 | 사용자 결정 |
| 2026-12-06 | PR 1을 둘로 나눈다. 1-1은 화면 기반, 1-2는 데이터 기반이다 | 사용자 결정. 리뷰할 양이 줄고, 1-1에서 토큰 값과 컴포넌트를 먼저 확인할 수 있다 |
| 2026-12-06 | 반응 단추는 이모지만 보여 준다(❤️ 좋아요, 😂 웃겨요, 🥹 뭉클해요, 👏 대단해요, user-flows D). 글자는 화면에 쓰지 않고, 단추마다 화면 읽기 프로그램이 읽을 이름("좋아요 2개")을 붙인다 | 사용자 결정. 시안은 그린 아이콘과 글자였다. 이모지는 iPhone과 Android에서 모양이 조금 다르게 보인다 |
| 2026-12-06 | 디자인 방향은 "이번 주 얼굴들"로 정한다. 홈 위쪽에 가족 얼굴 동그라미 줄(답한 사람은 따뜻한 색 테두리, 아직인 사람은 회색)을 두고, 그 아래 질문 한 줄과 답변하기 단추, 가족 답변의 얼굴 장면 카드가 세로로 이어진다. 흰 바탕에 강조색은 주홍(#C44B27) 하나, 글꼴은 Pretendard 하나다. 시안은 Claude 아티팩트 캔버스(비공개)에 있다 | 사용자 결정. 1차 시안 세 개(가족 신문, 주간 소포, 큰 글씨 거실)는 장식이 많아 조잡하거나 컨셉이 없다고 했다. 다시 그리기 전에 기준을 물었고, 좋아하는 앱은 인스타그램·BeReal과 토스, 원하는 느낌은 "따뜻하고 포근한"과 "소중한 걸 꺼내 보는", 홈의 주인공은 "가족의 얼굴(영상 장면)"이었다. 이 기준으로 그린 2차 시안 두 개(이번 주 얼굴들, 꺼내 보는 상자) 가운데 골랐다 |
| 2026-12-06 | 디자인 스킬은 역할을 나눠 일부만 쓴다. 방향 찾기는 frontend-design의 방법(방향마다 톤과 차별점을 적고 점수로 비교), 시안 보기는 Claude 아티팩트(artifact-design), RN 구현은 mobile-design과 building-native-ui, 점검은 ui-a11y와 ui-review의 체크리스트, 공통 상태 문구는 ux-copy다. 방향 시안은 2~3개를 홈·답변 상세·촬영 화면과 세 단계 크기로 나란히 보여 주고, 고른 방향을 토큰 값으로 정리한 뒤 대비를 계산한다 | 사용자 결정(제안을 고름). 설치된 디자인 스킬 16개를 읽어 보니 이 앱(노년층, 한글, React Native, 세 단계 크기)에 맞춘 것은 없었고, 대부분 웹(Tailwind, CSS)을 전제로 하거나 우리 기준보다 느슨했다(터치 44, 캡션 11~12pt, 대비가 모자란 회색). 그래서 ADR 0015를 어길 수 없는 조건으로 먼저 두고, 각 스킬에서 맞는 부분만 쓴다. 웹 전용 스타일 스킬(design-taste-frontend, high-end-visual-design, redesign-existing-projects, minimalist-ui)은 쓰지 않는다 |
| 2026-12-06 | 디자인은 2026년 10월 시안(따뜻한 흰 바탕, 노란 기본색)에서 시작하지 않고 새 방향을 시도한다. 설치된 디자인 스킬을 찾아 적용한다(PR 0) | 사용자 결정. 그때 시안이 마음에 들지 않았다 |
| 2026-12-06 | Expo SDK 58.1.1(React Native 0.88.1, React 19.3.0)로 올린다 | 사용자 결정. 그때까지 쓰던 57.0.7은 Hermes 메모리 증가 문제가 있는 버전이었고(57.0.9에서 고쳐짐, Expo "SDK 57" changelog의 Known regressions), 패키지 7개가 SDK가 기대하는 버전과 달랐다(expo-doctor). 스토어의 새 Expo Go는 SDK 58만 지원한다(Expo "SDK 58" changelog). 앱 코드가 거의 없는 지금 올리는 비용이 가장 작다. SDK 58에서 바뀐 것(iOS UIScene, React Native API 제거, Strict TypeScript API, expo-router의 옮겨지거나 없어진 API) 가운데 이 앱의 코드에 걸리는 것은 없었다(코드 검색, Expo Router 문서 "Migrate from SDK 57 to 58"). 그 문서가 권하는 대로 화면에서는 `router` 대신 `useRouter()`를 쓴다 |
| 2026-12-06 | lockfile을 다시 만든다(node_modules와 package-lock.json을 지우고 `npm install`). orval만 8.49.0으로 둔다 | 판단. 버전을 올린 뒤 SDK 57의 react-native 0.86.0이 루트에 남아 두 벌이 되었고, expo-modules-core가 expo 아래에만 깔려 jest-expo가 찾지 못했다. expo-doctor의 안내("delete your node_modules as well as your lockfile and reinstall")대로 다시 만들었다. orval은 8.52.0이 되면 생성 코드의 모양이 바뀌어(동작은 같음) 이번 PR 범위 밖이라 8.49.0으로 두었다. npm audit은 SDK 57일 때 34건(심각 1, 높음 5)에서 22건(모두 보통)으로 줄었다 |
| 2026-12-06 | 크기 토큰의 단계별 값은 시안 A(이번 주 얼굴들)의 세 단계 값을 그대로 쓴다. 줄 높이와 묶음 사이 간격은 구현하며 더했다. 글자 크기 하한은 14다 | 판단. 사용자가 세 단계를 바꿔 보며 고른 시안의 값이다. 하한 14는 1차 시안 때 제안하고 2차 시안도 그 기준으로 그렸다. 기존 하단 메뉴 글자가 10px였던 문제(P-23)를 막는다 |
| 2026-12-06 | 기기 글자 배율 상한(`maxFontSizeMultiplier`)은 1.3으로 두고, PR 2에서 iPhone 실기기로 확인해 정한다 | 판단. ADR 0015가 실기기로 정하라고 했다. 실기기 확인 전까지 쓸 값이 필요하다 |
| 2026-12-06 | 글꼴은 Pretendard 정적 OTF 4가지 굵기(약 1.6MB씩)를 저장소에 넣는다 | 판단. 2차 시안을 Pretendard 하나로 그렸다. SIL OFL 1.1이라 앱에 넣을 수 있고, 라이선스 파일을 같이 둔다. 일부 글자만 남겨 크기를 줄이면 예약 글꼴 이름(Reserved Font Name "Pretendard")을 쓸 수 없어(라이선스 3조) 그대로 넣는다 |
| 2026-12-06 | 공통 컴포넌트를 세 단계로 확인하는 도구는 앱 안의 개발용 미리보기 화면으로 한다 | 판단. ADR 0015가 구현할 때 고르라고 했다. 의존성을 더하지 않고, 시뮬레이터와 실기기에서 실제 글꼴과 기기 배율로 세 단계를 바꿔 볼 수 있다 |
| 2026-12-06 | 단추는 화면 읽기 프로그램이 단추의 글자를 그대로 읽게 하고, 아이콘은 읽지 않게 한다 | 판단. 테스트에서 아이콘 글꼴의 문자가 단추 이름에 섞이는 것을 발견했다 |
| 2026-12-06 | A-77(불러오기 실패 화면의 오류 상태)은 PR 1-2로 옮긴다 | 계획 변경. PR 1-1에서 오류 상태 컴포넌트와 다시 시도 단추는 만들고 테스트했지만, "불러오기에 실패한 화면"을 확인하려면 서버 데이터를 불러오는 장치(TanStack Query)가 있어야 한다. PR 1-2에서 불러오기 실패를 이 컴포넌트로 보여 주는 장치를 만들고 확인한다 |
| 2026-12-06 | 앱 링크 주소의 scheme은 `woorizip`으로 둔다 | 판단. Expo Router가 운영 빌드에는 scheme이 있어야 한다고 경고했다. 알림을 눌러 화면 열기(PR 9)에서 쓴다 |
| 2026-12-07 | E2E 도구는 Maestro로 한다 | 사용자 결정. Expo 문서가 E2E 예시로 다루는 도구가 Maestro이고("Run E2E tests on Expo Workflows with Maestro"), 흐름을 YAML로 쓰며 React Native의 testID를 `id`로 찾는다(Maestro 문서 "React Native"). CLI는 오픈소스다. Detox는 Expo 연동을 커뮤니티에 맡기고 있고("Expo integration with Detox is entirely a community-driven effort"), 공식으로 확인한 범위가 React Native 0.77~0.84라 이 앱(0.88)은 범위 밖이다(Detox 문서 "Environment Setup"). 무료 CLI를 GitHub Actions에서 돌리는 공식 예시는 없어 PR 1-4에서 직접 구성하며 확인한다. 공개 저장소라 GitHub의 표준 실행기(macOS 포함)는 무료다(GitHub 문서 "GitHub Actions billing") |
| 2026-12-07 | PR 1-2를 셋으로 나눈다. 1-2는 API 응답 필드 표시(서버), 1-3은 데이터 기반, 1-4는 E2E 도구다 | 사용자 결정. E2E는 앱 빌드와 시뮬레이터·에뮬레이터 CI가 따로 필요해 성격이 다르다. 응답 필드 표시는 1-3부터 모든 화면 PR이 쓰는 타입이라 먼저 고친다 |
| 2026-12-07 | 인증 없이 쓰는 API는 경로(`/auth/`)로 가린다. 이 경로에는 토큰을 붙이지 않고 401에도 재발급하지 않는다 | 판단. 생성된 요청 함수는 API마다 인증이 필요한지 알려 주지 않는다. 명세에서 인증을 요구하지 않는 API 9개가 모두 `/auth/` 아래에 있어서 경로로 가리고, 명세와 어긋나면 테스트가 실패하게 했다. 서버는 Spring Security의 resource server JWT 검증을 쓰므로, 만료된 토큰을 인증 없는 API에 붙여 보내면 거부될 수 있다(동작은 확인하지 않음) |
| 2026-12-07 | 재발급이 실패해도 서버가 refresh token을 거부했을 때(400, 401)만 토큰을 지우고 로그인 화면으로 보낸다. 연결 실패와 서버 오류(5xx, 429)면 토큰을 그대로 두고 오류를 보여 준다 | 판단. ADR 0009의 "재발급이 실패하면 로그인 화면으로 보낸다"를 서버가 거부한 경우로 읽었다. 잠깐 연결이 끊겼다고 로그아웃되면 연세 많은 사용자가 다시 로그인하지 못할 수 있다(ADR 0009 판단 기준 3, ADR 0019와 같은 이유) |
| 2026-12-07 | 불러오기는 연결 실패와 서버 오류(5xx)만 두 번까지 다시 시도하고, 4xx와 변경 요청(mutation)은 자동으로 다시 보내지 않는다 | 판단. 4xx는 다시 보내도 같은 답이 온다. 변경 요청을 자동으로 다시 보내면 같은 일이 두 번 될 수 있다. TanStack Query의 기본값은 불러오기 실패를 모두 세 번 다시 시도한다(TanStack Query 문서 "Query Retries") |
| 2026-12-07 | 오류 표의 문구는 서버 `ErrorCode`의 문구를 앱 말투(해요체)로 옮기고, 다음 행동은 다시 시도, 다시 로그인, 입력 고치기 셋으로 나눈다. 문구는 화면 PR에서 실제 화면에 놓아 보고 고친다 | 판단. 문구의 뜻은 서버와 같게 두고 말투만 앱에 맞춘다. 오류 상태에는 항상 다음 행동을 보여 준다(ADR 0015) |
| 2026-12-08 | 앱 식별자는 `com.woorizip.app`이다 | 사용자 결정. 기존 팀 프로젝트는 웹 앱이라 쓰던 값이 없고, 팀원 누구도 이 이름을 쓰지 않는다. `com.`은 필수가 아니고, 도메인을 거꾸로 쓰는 관례에서 흔한 모양이다 |
| 2026-12-08 | E2E는 출시용 빌드(Release)를 직접 만들어 시뮬레이터와 에뮬레이터에 설치하고 돌린다 | 사용자 결정. JS가 앱 안에 들어가 Metro 없이 돌아 실제 앱과 가장 가깝다. Expo Go에서 여는 방법은 빌드가 없어 빠르지만 Expo Go 안에서 도는 앱이라 실제 앱과 다르고, 푸시처럼 Expo Go에서 안 되는 기능은 나중에 바꿔야 한다 |
| 2026-12-08 | E2E CI는 앱이 바뀐 PR마다 돌리고, 처음에는 필수 검사로 두지 않는다(2026-12-11 바뀜) | 사용자 결정. E2E는 단위 테스트보다 느리고 흔들릴 수 있다. 몇 번 돌려 안정적이면 필수 검사로 올린다. ADR 0016과 달라 [ADR 0021](../adr/0021-app-e2e-in-ci.md)로 썼다 |
| 2026-12-08 | 이 컴퓨터에 Maestro와 Android SDK(명령줄 도구, 에뮬레이터)를 설치한다 | 사용자 결정. Android 흐름도 로컬에서 고치고 확인할 수 있다 |
| 2026-12-09 | E2E 빌드 스크립트는 `expo prebuild` 뒤에 `package.json`을 원래대로 되돌린다 | 판단. prebuild가 `ios`, `android` 스크립트를 `expo start --ios`에서 `expo run:ios`로 바꾸는데, 이를 막는 옵션이 없다(`npx expo prebuild --help`). 개발할 때는 지금처럼 Expo Go로 연다 |
| 2026-12-09 | Android SDK의 에뮬레이터는 SDK 안에 설치한 `cmdline-tools;latest`의 avdmanager로 만든다 | 겪은 문제. Homebrew로 설치한 avdmanager는 `~/Library/Android/sdk`에 받은 시스템 이미지를 찾지 못하고 "null"만 냈다. SDK 안의 avdmanager로는 만들어졌다 |
| 2026-12-09 | CI의 expo-doctor는 오프라인 모드(`EXPO_OFFLINE=1`)로 돌린다. Expo의 새 패치는 로컬에서 `npm run doctor`로 보고 따로 올린다 | 사용자 결정. PR 1-4의 mobile-test가 이 PR과 관계없이 실패했다. Expo가 SDK 58의 새 패치(expo 58.1.2, expo-router 58.0.35, react-native-screens 4.31.0 등)를 내자, expo-doctor가 설치된 버전을 그 최신 버전과 비교했기 때문이다. mobile-test는 필수 검사라 이대로면 Expo가 패치를 낼 때마다 상관없는 앱 PR도 막힌다. 오프라인 모드는 설치된 SDK가 정한 버전과 비교하며, 설치된 react-native-screens의 버전을 바꾸면 여전히 실패하는 것을 확인했다 |
| 2026-12-09 | E2E는 기다리지 않고 병합한다(2026-12-11 바뀜). E2E는 앱이 실제로 실행하는 코드가 바뀐 PR만 돌리고, 테스트 파일, 타입 검사 고정 파일, 린트와 테스트 설정, 문서만 바뀌면 건너뛴다 | 사용자 결정. 첫 CI 실행에서 Android가 13분 32초, iOS가 25분 넘게 걸려 PR마다 기다리면 시간이 너무 든다고 했다. E2E는 필수 검사가 아니라 병합을 막지 않는다. 경로 조건은 예시 파일 목록 14가지로 의도대로 가르는지 확인했다. 빌드 캐시는 필수 검사로 올릴지 정할 때 본다(ADR 0021 후속 작업) |
| 2026-12-09 | PR 2의 녹화 확인은 Xcode로 만든 개발용 빌드로 iPhone에서 한다 | 사용자 결정. 실제 앱과 같은 방식이다. Expo Go도 같은 expo-camera를 담고 있지만, 스토어의 Expo Go가 SDK 58을 지원하는지는 문서로 확인하지 못했다 |
| 2026-12-09 | iOS 카메라와 마이크 권한 문구는 PR 2에서는 임시로 두고, 실제 촬영 화면(PR 6)에서 다시 정한다 | 사용자 결정. 문구는 app.json에 들어가 앱 전체에 쓰이므로 촬영 화면과 함께 정한다 |
| 2026-12-10 | iOS 녹화는 `videoQuality="720p"`, `codec: 'avc1'`, `videoBitrate: 3_500_000`을 함께 준다 | 판단. iPhone 실기기 결과(아래 "PR 2 결과"), 아무것도 주지 않으면 HEVC 1080p 약 10Mbps, H.264만 주면 1080p 약 15.4Mbps, 720p와 H.264만 주면 약 7.6Mbps로 3분에 100MB를 넘는다. 셋을 함께 주면 720x1280, H.264, 약 3.5Mbps다. `videoQuality`는 타입 설명에 Android 전용이라고 되어 있지만 expo-camera 58.0.14의 iOS 코드는 이 값으로 녹화 해상도(`AVCaptureSession.Preset.hd1280x720`)를 정하고, 값이 없으면 1080p를 쓴다(`CameraViewModule.swift`, `CameraRecordingOptions.swift`) |
| 2026-12-10 | iOS 녹화본(mov)은 앱에서 업로드 전에 mp4로 옮긴다. AVFoundation 패스스루 내보내기로 영상과 소리는 다시 인코딩하지 않고 그릇만 바꾸며, 저장소 안의 로컬 Expo 모듈(`apps/mobile/modules/video-container`)로 만든다. iPhone에서 3분 파일을 옮기는 시간을 재서 사용자가 기다림을 느낄 정도면 다시 정하기로 했고, 0.93초가 걸려 그대로 간다 | 사용자가 "사용자가 불편함을 느끼지 않는 방향으로" 앱에서 옮기기와 서버에서 옮기기 가운데 골라 달라고 맡겨 골랐다. expo-camera는 iOS에서 녹화본을 항상 `.mov`로 저장하고 바꾸는 옵션이 없다(`CameraVideoRecording.swift`). 서버에서 옮기면 녹화한 사람은 기다리지 않지만, 서버 작업이 끝나기 전에는 가족이 원본 mov로 봐야 하고 Android와 웹에서 mov가 재생되는지는 확인하지 못했다. 앱에서 옮기면 처음 올라간 파일부터 mp4라 서버 규칙(ADR 0003의 mp4, 업로드 조건 `video/mp4`)을 바꾸지 않는다. 패스스루로 mp4에 다시 담는 것은 Mac에서 받은 녹화본으로 확인했다(`avconvert --preset PresetPassthrough`와 `ffmpeg -c copy` 모두 같은 H.264 720x1280, AAC, 크기 거의 그대로). Android 쪽 expo-camera 코드는 녹화본을 `.mp4`로 만든다(`ExpoCameraView.kt`, 실기기 확인은 못 함) |
| 2026-12-10 | 같은 `ios` 폴더에서 출시용 빌드(E2E)를 한 뒤 기기용 개발 빌드를 하려면 `ios`를 지우고 다시 만든다 | 겪은 문제. React Native와 Expo의 미리 빌드된 묶음(React 코어, Hermes, ReactNativeDependencies, ExpoModulesCore 등)은 빌드할 때 표시 파일(`.last_build_configuration`)을 보고 개발용과 출시용을 바꿔 끼운다. pod 설치는 이 표시 파일만 지우고 내용물은 그대로 두는 것을 확인했다. 그래서 출시용 빌드 뒤 pod 설치를 하면 내용물은 출시용인데 표시가 없거나 `debug`가 되고, 다음 개발용 빌드는 교체를 건너뛴다. 이번에는 링크 오류(`RCTReconnectingWebSocket` 없음), 실행 직후 종료(Hermes 심볼 없음), 개발 서버에 붙을 때 종료(ExpoModulesCore와 React 코어의 불일치) 순서로 나타났다. E2E 빌드 스크립트는 매번 `prebuild --clean`으로 새로 만들어 이 문제가 없다 |
| 2026-12-10 | app.json의 플러그인 설정을 바꾸면 `ios`를 다시 만든다. 이때 Xcode는 닫는다 | 겪은 문제. `ios`가 카메라 설정보다 먼저 만들어져 Info.plist에 카메라 권한 문구가 없었고, 앱이 카메라에 접근하는 순간 iOS가 앱을 껐다(충돌 기록의 `NSCameraUsageDescription`). 고치려고 `npx expo prebuild --platform ios --no-install`을 돌렸더니 `--clean` 없이도 `ios`를 지우기 시작했고, Xcode가 그 폴더에 쓰고 있어 중간에 실패했다. prebuild가 왜 지웠는지는 확인하지 못했다. `ios`를 지우고 `npx expo run:ios --device`로 다시 만들어 해결했다 |
| 2026-12-10 | 기기 글자 배율 상한(`maxFontSizeMultiplier`)은 1.3으로 정한다 | 판단. iPhone에서 "더 큰 텍스트"를 끝까지 올리고 크게 단계로 컴포넌트 미리보기를 봤을 때 글자와 단추가 잘리거나 겹치지 않았다(위 "PR 2 결과"). 1.3보다 큰 값은 시험하지 않았다. ADR 0015가 실기기로 보라고 한 핵심 화면(홈, 촬영, 답변 상세, 보관함)은 아직 없어서, 각 화면 PR에서 같은 방법으로 본다 |
| 2026-12-10 | 앱의 글자(AppText)는 iOS에서 한글을 단어 단위로 줄바꿈한다(`lineBreakStrategyIOS="hangul-word"`) | 겪은 문제. React Native의 iOS 기본값은 `'none'`이고(`TextProps.js`), 이때 한글이 글자 단위로 줄바꿈되어 "이야 / 기"처럼 단어가 갈라졌다. 글자를 키울수록 줄이 자주 바뀌어 더 잘 보인다. 바꾼 뒤 iPhone에서 "이야기"가 한 단어로 넘어가는 것을 확인했다. Android는 이번에 보지 않았다 |
| 2026-12-10 | 녹화 확인 화면과 앞으로의 촬영 화면을 위해 `expo-dev-client`를 넣는다. 그래서 `npm run mobile:start`는 개발용 빌드로 열고, Expo Go로 열 때는 `--go`를 붙인다 | 확인한 것. Expo CLI는 `expo-dev-client`가 의존성에 있으면 개발용 빌드 모드로 시작한다(`@expo/cli`의 `detectDevClient.js`, `npx expo start --help`의 `-g, --go`). 로컬 Expo 모듈(mp4로 옮기기)은 Expo Go에 없어서, Expo Go에서는 옮기지 않고 받은 주소를 그대로 돌려준다 |
| 2026-12-10 | 루트 `.gitignore`의 `ios/`, `android/` 줄을 지운다. 생성되는 네이티브 폴더는 `apps/mobile/.gitignore`의 `/ios`, `/android`가 무시한다 | 겪은 문제. 루트 규칙은 이름이 `ios`인 폴더를 어디서나 무시해, 로컬 모듈의 Swift 코드(`modules/video-container/ios`)가 커밋에서 빠질 뻔했다. expo-doctor가 "local Expo modules are gitignored"로 알려 주었다. 앱 폴더의 규칙은 그 폴더 바로 아래만 무시한다(`git check-ignore -v`로 확인) |
| 2026-12-10 | 테스트용 QueryClient는 `gcTime: Infinity`로 만든다 | 겪은 문제. 앱 테스트를 돌릴 때마다 "A worker process has failed to exit gracefully" 경고가 났다. 파일마다 따로 돌려 보니 `query-view-test.tsx`에서만 났고, TanStack Query가 쿼리마다 캐시 정리 타이머(기본 5분)를 걸어 두기 때문이었다. `gcTime`이 Infinity면 타이머를 걸지 않고(`@tanstack/query-core` 5.108.6의 `removable.js`), 바꾼 뒤 경고가 사라졌다. PR 1-3에서 생긴 경고로, 이번 PR의 검사를 돌리다 찾아 같이 고친다 |
| 2026-12-10 | PR 3을 셋으로 나눈다. 3-1은 로그인과 화면 이동 기반, 3-2는 가입, 3-3은 비밀번호 재설정이다(위 표) | 사용자 결정. 화면 10개, 서버를 띄우는 E2E, 작은 서버 변경이 한 PR에 들어가면 리뷰할 양이 많다 |
| 2026-12-10 | 약관 동의 화면(화면 A-04)의 약관 상세 보기는 약관과 개인정보 처리방침 문서를 쓴 뒤 붙인다. PR 3-2에서는 약관 목록, 전체 동의, 항목별 동의만 만든다 | 사용자 결정. 두 문서가 아직 없다(STATUS의 "약관 문서는 아직 없음", 개인정보 처리방침 "미착수") |
| 2026-12-10 | 서버가 필요한 E2E 흐름(가입, 로그인, 재설정)은 Android E2E에서만 돌린다. iOS E2E는 서버 없이 도는 흐름만 돌린다. iOS에서만 다르게 동작하는 것(키보드, 코드 자동 채우기)은 화면 PR마다 시뮬레이터로 직접 본다 | 사용자 결정. iOS 작업이 이미 가장 길고(27~41분), macOS 실행기는 서비스 컨테이너를 쓸 수 없어 PostgreSQL을 따로 설치해야 한다(GitHub 문서 "Communicating with Docker service containers": "you must use an Ubuntu runner"). 인증 화면은 두 플랫폼이 같은 JS 코드를 쓰므로 흐름이 망가지면 Android에서 잡힌다(판단). ADR 0021이 "방법은 그 PR에서 정한다"고 남긴 후속 작업이라, PR 3-1에서 구현한 뒤 ADR 0021 후속 작업에 결과를 적는다 |
| 2026-12-10 | PR 3을 시작하기 전에 E2E 한 번의 시간을 줄이는 PR(2-1)을 먼저 한다 | 사용자 결정. 서버를 띄우는 흐름이 더해지기 전에 지금 시간부터 줄인다. ADR 0021은 빌드 캐시를 필수 검사로 올릴지 정할 때 보기로 했었다 |
| 2026-12-10 | E2E 빌드는 네이티브 코드가 그대로면(키가 같으면) 이전 출시용 빌드를 다시 쓰고 JS 번들만 새로 넣는다. Maestro의 iOS 드라이버 시작 시간 제한은 300초로 늘린다. 방법은 위 "PR 2-1" | 판단. 출시용 빌드 시간의 대부분이 네이티브 컴파일이고, 앞으로의 화면 PR은 대부분 JS만 바꿀 것으로 본다. 로컬에서 같은 JS로 재사용한 결과가 전체 빌드와 같았다(위 "PR 2-1 로컬 확인"). 300초는 기본값 120초를 넘겨 실패한 실행(시뮬레이터 준비 9분 40초)을 보고 넉넉히 잡은 값이다 |
| 2026-12-10 | iOS 시뮬레이터는 출시용 빌드가 끝난 뒤에 켠다. 작업을 시작할 때 켜서 빌드와 동시에 부팅하던 방법은 되돌린다 | 겪은 문제. 동시에 켠 CI 첫 실행에서 모든 단계가 느려졌고, 빌드 중 Expo 모듈 스캔이 5초 제한을 넘겨 iOS 빌드가 실패했다(위 "PR 2-1 CI 확인"). 아끼려던 시간은 시뮬레이터 준비 2분 40초(흔들린 실행에서 9분 40초)였다 |
| 2026-12-11 | Android E2E(`e2e-changes`, `e2e-android`)를 main의 필수 검사로 둔다. iOS E2E는 PR에서 돌리지 않고 main에 병합된 커밋과 수동 실행에서 돌려, 테스트 배포할 커밋을 가린다 | 사용자 결정. 필수가 아닌 E2E는 병합을 막지 않아, 결과를 보고 고치는 일이 사람의 습관에 달린다. 사용자는 병합 흐름이 누가 지켜보지 않아도 설명되어야 한다고 했다. 결정할 때까지(2026-12-09~11, #42 병합 전) Android는 11번 모두 통과했고, iOS는 4번 실패했는데 그중 셋은 앱과 관계없는 실행기와 시뮬레이터 문제였다. 0021의 규칙을 바꾸므로 [ADR 0022](../adr/0022-app-e2e-required-checks.md)로 썼다 |
| 2026-12-12 | 로그인 상태로 Expo Router의 화면 묶음을 나누고(`Stack.Protected`), 묶음마다 막혔을 때 갈 화면(`redirectTo`)을 정한다. 로그인하면 홈, 사용자가 로그아웃하면 시작 화면, 서버가 refresh token을 거부해 세션이 끝나면 로그인 화면이다 | 겪은 문제. `redirectTo`가 없으면 막힌 묶음에서 갈 수 있는 첫 화면으로 옮겨지는데, 로그아웃 상태로 켜면 시작 화면 대신 로그인 화면이 열렸다(`renderRouter` 화면 테스트). `redirectTo`를 빼면 화면 이동 테스트 9개가 실패한다(위 "PR 3-1 로컬 확인"). 세션이 끝났을 때 로그인 화면으로 보내는 것은 ADR 0009의 "재발급이 실패하면 로그인 화면으로 보낸다"를 따른다. 처음에는 시작 화면으로 보냈고 리뷰가 ADR과 다르다고 지적했다 |
| 2026-12-12 | 로그인 화면의 이메일 가입과 비밀번호 찾기 단추는 그 화면을 만드는 PR 3-2, 3-3에서 넣는다. 자리는 로그인 단추 아래의 보조 단추 두 개다 | 사용자 결정, 2026-12-13. 갈 화면이 없는 단추는 눌러도 아무 일이 없거나 "준비 중" 안내가 필요하고, 테스트가 곧 지울 동작을 확인하게 된다. user-flows 5장의 화면 A-02 주요 행동에는 두 단추가 있다 |
| 2026-12-12 | 로그인하면 가족 유무와 관계없이 임시 홈으로 간다. 임시 홈은 별명, 지금 화면 크기 단계, 로그아웃 단추를 보여 준다 | 사용자 결정, 2026-12-13. 가족 연결 화면(화면 A-07)은 PR 4에서 만든다. 로그아웃의 원래 자리는 내 정보 > 계정(화면 M-07, PR 8)이고, 홈은 PR 5에서 바뀐다 |
| 2026-12-12 | 로그인한 이메일은 AsyncStorage(`woorizip.lastEmail`)에 두고 로그아웃해도 지우지 않는다. 회원 탈퇴 때 지운다 | 사용자 결정, 2026-12-13. 목적이 이메일을 잊은 사용자를 돕는 것이다(auth.md 남은 일). 이메일만으로는 로그인할 수 없어 SecureStore에 두지 않는다. 탈퇴 때 지우는 것은 탈퇴 화면(PR 8)에서 한다 |
| 2026-12-12 | 잠긴 오류(`LOGIN_LOCKED`, `INVITE_CODE_LOCKED`)는 서버가 준 `Retry-After`로 남은 시간을 보여 준다. 60초 미만은 초, 60초 이상은 분으로 올림한다 | 사용자 결정, 2026-12-13. "잠시 뒤에"보다 언제 다시 할지 알 수 있다. auth.md의 정한 것(2026-11-26)이 이 표시를 위해 남은 시간을 주기로 했었다 |
| 2026-12-12 | 로그인할 때 `GET /me`로 계정의 화면 크기 단계를 적용하고 기기에 저장한 뒤 로그인 상태로 바꾼다. `/me`가 실패하면 기기의 단계를 그대로 두고 로그인은 진행한다 | 사용자 결정, 2026-12-13. 홈이 처음부터 계정의 단계로 그려진다. 단계는 화면 표시 설정이라 불러오지 못했다고 로그인을 막을 정도는 아니라고 봤다. 그래서 이 요청은 다시 시도하지 않고 오프라인이어도 기다리지 않는다. 홈은 30초 안에는 이 결과를 다시 쓴다(위 PR 3-1). A-76은 고른 단계를 계정에 저장하는 PR 8 뒤에 성립하므로 `미구현`으로 둔다 |
| 2026-12-12 | 로그인 요청은 기기가 오프라인이어도 보내 바로 실패시키고 연결 안내를 보여 준다(`networkMode: 'always'`) | 사용자 결정, 2026-12-13. 기본값(`online`)이면 오프라인일 때 단추가 오류 없이 계속 돌고, 연결되면 멈춘 로그인이 저절로 나간다(TanStack Query 문서 "Network Mode", 위 PR 3-1). ADR 0015의 "오류 상태에는 항상 다음 행동을 함께 보여준다"에 맞춘다 |
| 2026-12-12 | Android E2E 빌드에서만 평문 http를 허용한다. `app.config.js`가 `E2E_ALLOW_CLEARTEXT=1`일 때만 expo-build-properties의 `android.usesCleartextTraffic`을 켜고, `e2e/build.sh`와 `e2e/native-key.sh`가 Android일 때 이 값을 켠다 | 사용자 결정, 2026-12-13. 에뮬레이터는 `http://10.0.2.2:8080`으로 컴퓨터의 서버에 닿는데, 이 값이 없는 출시용 APK는 연결 오류가 났다. 운영 빌드에는 들어가지 않는 것을 매니페스트로 확인했다(위 "PR 3-1 로컬 확인") |
| 2026-12-12 | 서버가 필요한 E2E 흐름은 `e2e/flows` 안이 아니라 옆 폴더 `e2e/server-flows`에 둔다. E2E 계정은 가입 API를 부르는 `e2e/create-account.js`로 만든다 | 겪은 문제. 하위 폴더에 두고 두 폴더를 함께 주면 Maestro가 서버 흐름을 두 번 돌렸다(위 PR 3-1). 계정을 DB에 직접 넣으면 BCrypt 해시와 동의 기록을 따로 만들어야 해서 쓰지 않는다(판단) |
| 2026-12-12 | CI의 E2E 변경 확인이 앱(`app`)과 서버(`server`, `apps/api/`에서 테스트 코드를 뺌)를 따로 본다. Android E2E는 둘 중 하나가 바뀌면 돌고, iOS E2E는 앱이 바뀔 때만 돈다 | 사용자 결정, 2026-12-13. Android E2E가 서버를 띄워 부르므로 서버 코드도 E2E가 실제로 실행하는 코드다(2026-12-09 사용자 결정의 기준). 서버만 바꾼 PR도 필수 검사인 Android E2E를 기다린다. 채택된 ADR 0021, 0022의 경로 조건을 바꾸므로 [ADR 0023](../adr/0023-e2e-on-server-changes.md)로 썼다. 출력 하나를 두 플랫폼이 같이 쓰면 서버만 바뀐 main 커밋에서 서버 흐름을 돌리지 않는 iOS E2E도 돌아 출력을 나눴다(리뷰 지적) |
| 2026-12-12 | PR 3-2의 서버 변경(가입 코드 요청 응답에 코드 만료 시각과 남은 초 넣기)을 떼어 작은 PR(3-2a)로 먼저 낸다. 비밀번호 재설정 코드 요청 응답(PR 3-3이 쓰는 값)도 같은 방식이라 함께 넣는다. PR 표에는 앞서 뗀 1-2처럼 따로 줄을 둔다. 설계와 결과는 [plans/auth.md](auth.md)의 정한 것에 적는다 | 사용자 결정. PR 3-1(앱 로그인 화면)과 같은 때에 진행할 수 있고, PR 3-2와 3-3은 화면만 리뷰하면 된다. 서버 변경은 앱 화면 없이 서버 테스트로 확인할 수 있다. 3-2 줄에 함께 적으면 이 PR을 병합해도 3-2가 "할 일"로 남아 PR 번호를 적을 곳이 없다 |
| 2026-12-13 | PR 3-1a에서 앱 아이콘, 로고와 함께 시작 화면과 로그인 화면의 배치와 간격을 고친다. 시안을 세 단계 크기로 그려 사용자가 고른 뒤 고친다 | 사용자 결정. PR 3-1의 두 화면은 시안 없이 공통 부품을 쌓아 만들었다(2026-12-06 시안은 홈, 답변 상세, 촬영 화면만 그렸다). 보통 단계에서 머리글의 왼쪽 선이 입력칸 20pt, 뒤로 화살표 34pt(52pt 터치 상자 가운데의 24pt 아이콘), 제목 80pt로 갈라지고, 화면 틀(`Screen`)이 모든 요소 사이에 같은 간격(`space.section`)을 줘 묶음이 드러나지 않는다. 시작 화면은 왼쪽 정렬한 글자 묶음이 남은 공간의 세로 가운데에 떠 있다. 머리글과 화면 틀은 공통 부품이라 고치면 이후 화면에도 퍼지므로 시안을 보고 정한다 |
| 2026-12-14 | E2E login 흐름은 로그인 단추 대신 키보드의 이동 키로 보내고, 틀린 비밀번호 뒤에는 칸을 지우지 않고 로그인 화면을 새로 열어 다시 넣는다 | 겪은 문제. CI 에뮬레이터 화면(320x640)에서 키보드가 로그인 단추를 덮었고, 지우고 다시 쓴 비밀번호 칸에 맞는 비밀번호가 들어 있지 않았다(위 "PR 3-1 첫 CI 실행의 Android E2E 실패"). 단추 누르기는 화면 이동 테스트가 확인한다 |
| 2026-12-18 | PR 8에서 고른 화면 크기를 계정에 저장하는 서버 API를 떼어 작은 PR(8-1)로 먼저 낸다 | 사용자 결정. 색상을 정하기 전에도 할 수 있고, DB에 저장할 칸(`users.screen_size`)과 조회 API(`GET /me`)가 이미 있다. PR 8은 화면만 리뷰하면 된다 |
| 2026-12-18 | API는 `PATCH /me` `{screenSize}`이고 바뀐 내 계정(`GET /me`와 같은 모양)을 돌려준다. `screenSize`는 꼭 보내야 한다. 저장은 계정을 읽고 나서 고치지 않고 `UPDATE` 한 번으로 한다 | 판단. 바뀐 계정을 돌려주면 앱이 계정 쿼리를 응답으로 바로 채워 `/me`를 다시 부르지 않아도 된다. 0단계에서 바꿀 수 있는 계정 항목은 화면 크기뿐이라 빈 요청은 실수로 보고 400으로 거부한다. 1단계에 별명 같은 항목이 늘면 그때 보낸 항목만 고치게 바꾼다. 읽고 나서 고치면 그사이 다른 기기에서 탈퇴했을 때 저장할 행이 없어 500이 나고, `UPDATE` 한 번이면 바뀐 행이 0개라 401로 답할 수 있다 |

## 남은 일

- 기기 글자 배율 상한: 1.3은 임시 값이다. 크게 단계에서 기기 글자 크기를 가장 크게 해도 화면이 깨지지 않는지 iPhone 실기기로 보고 정한다. 시점: PR 2(녹화 형식 실기기 확인). 2026-12-10 처리했다(1.3으로 정함)
- 녹화본을 mp4로 옮긴 뒤 처리: 옮기기가 실패하면 어떻게 할지(다시 시도, 원본을 보존하고 알리기), 옮긴 뒤 원본 mov를 지우는 시점, Expo Go처럼 모듈이 없는 iOS 환경을 막을지는 실제 촬영·업로드 흐름에서 정한다. 시점: PR 6
- Android 녹화 형식과 크기(A-12, A-30의 Android): expo-camera Android 코드는 `.mp4`로 녹화하지만 코덱과 크기는 실기기로 확인해야 한다. A-12와 A-30은 ADR 0007이 두 플랫폼의 확인으로 정해 두어, iOS는 확인했지만 Android를 확인할 때까지 `미구현`으로 둔다(판단). 시점: Android 폰을 쓸 수 있게 된 뒤(위 "실기기와 외부 조건")
- 서버가 720p인지 판단하는 방법: iOS 녹화본은 픽셀이 가로로 저장되고 회전 정보로 세로를 나타낼 수 있다(위 "PR 2 결과"). 분석 워커의 PROBE 단계는 회전 정보를 보고 짧은 변이 720인지로 판단해야 한다. 워커는 아직 저장소에 없다. 시점: AI 워커 작업(이 계획 밖)을 시작할 때 03-architecture의 PROBE 항목과 함께 정한다
- 화면 A-14와 A-12의 남은 시간: 코드 요청 응답의 `expiresInSeconds`를 응답을 받은 순간부터 센다([plans/auth.md](auth.md) 정한 것 2026-12-12). 응답 처리와 네트워크 시간만큼 실제 만료보다 조금 길게 세어지므로 여유를 둘지 정한다. 시점: 먼저 만드는 PR 3-2(A-14)에서 정하고, PR 3-3(A-12)은 같은 방식을 쓴다. 코드를 다시 요청해 429를 받을 때 언제 다시 할 수 있는지 알려 주는 것은 2026-12-17 PR 3-2b에서 정했다([plans/auth.md](auth.md) 정한 것 2026-12-17)
- 화면 크기 단계를 계정에 저장(A-76): 로그인하면 계정의 단계를 적용하는 것은 PR 3-1, 가입 중 고르기는 PR 3-2, 내 정보에서 바꾸기는 PR 8에서 한다. 계정 설정을 저장하는 서버 API도 PR 8에서 더한다. 2026-12-12 PR 3-1에서 로그인할 때 적용하는 부분을 했다. A-76은 고른 단계가 계정에 저장되어야 성립하므로 PR 8 뒤에 상태를 바꾼다. 2026-12-18 저장하는 서버 API를 PR 8-1로 떼어 만들었다(정한 것 2026-12-18). 남은 것은 가입 중 고르기(PR 3-2)와 내 정보에서 바꾸기(PR 8)이고, 앱이 바꾼 값을 보내지 못했을 때(오프라인 등) 어떻게 할지도 PR 8에서 정한다
- 약관 상세 보기(화면 A-04): 약관과 개인정보 처리방침 문서가 아직 없다. 시점: 두 문서를 쓴 뒤(출시 필수 항목, STATUS)
- mp4로 옮기는 모듈의 iOS 18 분기(`VideoContainerModule.swift`의 `#available(iOS 18.0, *)`): Xcode 27.2 SDK에서 `export(to:as:)`는 iOS 13부터 쓸 수 있어(`@backDeployed(before: iOS 26.0)`) 옛 방식(`exportAsynchronously`) 분기가 필요 없다. 시점: 촬영·업로드 흐름에서 이 모듈을 다시 손보는 PR 6
- 배치 토큰(ADR 0015의 `layout.gridColumns` 등): 단계마다 칸 수가 달라지는 화면이 아직 없어 만들지 않았다. 시점: PR 7(보관함)
- 그림자와 움직임 토큰(03-architecture 10장): 지금 공통 컴포넌트는 쓰지 않는다. 시점: 그림자나 움직임을 처음 쓰는 화면 PR
- Android 에뮬레이터에서 로컬 API 서버 주소: 2026-12-10 확인했다. 에뮬레이터 안의 127.0.0.1은 에뮬레이터 자신이고, 컴퓨터의 localhost는 `10.0.2.2`로 닿는다(Android 문서 "Emulator networking address": "Special alias to your host loopback interface"). 출시용 빌드는 평문 http를 허용하는 설정(`usesCleartextTraffic`)이 생성된 개발용 매니페스트에만 있다. 그래서 Android E2E 빌드에서 이 주소를 쓰려면 따로 켜야 할 것으로 본다(판단, Android의 기본값은 문서로 확인하지 못함). 시점: 서버를 부르는 첫 흐름이 생기는 PR 3-1에서 `.env.example`에 적고 E2E 빌드에 반영한다. 2026-12-12 처리했다. `.env.example`에 에뮬레이터 주소를 적었고, Android E2E 빌드에서만 평문 http를 켠다. 켜지 않은 출시용 APK는 로그인할 때 연결 오류가 나서 기본값이 막혀 있는 것도 확인했다(PR 3-1)
- 로그인한 뒤 가족 유무로 첫 화면 나누기: user-flows A 흐름은 가족이 없으면 가족 연결(화면 A-07)로 간다. 지금은 모두 임시 홈으로 간다. 시점: 가족 연결 화면을 만드는 PR 4
- 로그인 화면의 이메일 가입, 비밀번호 찾기 단추: 시점: 가입 화면 PR 3-2, 재설정 화면 PR 3-3에서 화면과 함께 넣는다. 가입이 끝나 세션을 시작할 때도 이메일을 기억한다(`signIn`에 이메일을 넘김)
- 앱 아이콘과 시작 화면 로고: 앱 아이콘이 아직 Expo 기본 그림이라 시작 화면(화면 A-01)의 로고 자리에 서비스 이름 글자를 두었다. 시점: PR 3-1 바로 다음 PR 3-1a(2026-12-13 사용자 제안). 시안을 만들어 사용자가 고른 뒤 넣는다. 시작 화면과 로그인 화면의 배치와 간격(머리글 정렬, 화면 틀의 간격)도 같은 시안으로 고친다(2026-12-13 사용자 결정). 작은 화면(320x640)에서 키보드가 로그인 단추를 덮는 것도 이때 함께 본다(2026-12-14 E2E에서 확인, 위 "PR 3-1 첫 CI 실행의 Android E2E 실패")
- 임시 홈의 로그아웃 단추: 원래 자리는 내 정보 > 계정(화면 M-07)이다. 시점: PR 8에서 옮기고, 임시 홈은 PR 5에서 바뀐다
- 회원 탈퇴 때 기억한 이메일 지우기: 시점: 탈퇴 화면 PR 8
- 로그인 오류 문구를 화면 읽기 프로그램이 실제로 읽는지: `announceForAccessibility`를 부르는 것까지만 테스트로 봤다. 시점: iPhone 실기기의 VoiceOver는 PR 3-1a를 병합하기 전에 사용자와 확인하고(2026-12-14 사용자 결정으로 PR 3-1 병합 전에서 옮김. PR 3-1a가 로그인 화면 배치를 바꾸므로 바뀐 화면에서 한 번 본다), Android의 TalkBack은 Android 폰을 쓸 수 있게 된 뒤(위 "실기기와 외부 조건")
- 만료된 세션으로 앱을 켤 때 홈이 잠깐 보이는 것: 시작 화면(splash)을 걷기 전에 재발급을 한 번 해 볼지 정한다. 그러면 깜빡임은 없지만 앱이 켜질 때마다 서버를 기다린다. 시점: 홈 화면을 만드는 PR 5
- CI에서 서버를 켜는 방법: 지금은 앞 단계에서 `nohup ... &`로 켠다. 리뷰는 GitHub이 2026-06-25부터 단계를 백그라운드로 돌리는 `background: true`를 문서로 제공한다고 알려 주었는데, GitHub 문서를 직접 확인하지 못했다. 시점: PR 3-1을 올린 뒤 CI 첫 실행에서 지금 방법이 동작하는지 보고 정한다. 2026-12-14 정했다. 두 실행 모두 앞 단계에서 켠 서버가 에뮬레이터 단계까지 살아 있어 지금 방법을 그대로 둔다(판단, 위 "PR 3-1 CI 시간")
- 서버를 띄우는 Android E2E의 CI 실행: 로컬에서만 돌렸다. 앞 단계에서 켠 서버가 에뮬레이터 단계까지 살아 있는지, 걸리는 시간이 얼마나 늘었는지 본다. 첫 실행은 Android 네이티브 빌드 키가 바뀌어 전체 빌드를 한다. 시점: PR 3-1을 올린 뒤. 2026-12-14 처리했다. 빌드를 재사용한 실행이 6분 36초에 통과했다(위 "PR 3-1 CI 시간")
- E2E를 필수 검사로 올릴지: CI 실행 시간과 흔들림을 보고 정한다. 2026-12-09 main 실행에서 iOS가 한 번 흔들렸다(위 "PR 2-1"). 2026-12-10 PR #42 첫 실행의 iOS 빌드는 Expo 모듈 스캔의 5초 제한에 걸려 실패했다(위 "PR 2-1 CI 확인"). 시점: PR 2-1을 병합하고 몇 번 실행을 본 뒤, PR 3-1을 병합하기 전에 사용자에게 묻는다(ADR 0021). 2026-12-11 정했다. Android E2E를 필수 검사로 올리고 iOS E2E는 PR에서 뺐다(PR 2-2, [ADR 0022](../adr/0022-app-e2e-required-checks.md))
- 테스트 배포를 iOS E2E에 묶기: 테스트 배포 workflow가 아직 없어 iOS E2E 결과가 막는 것이 없다. 그 workflow를 만들 때 배포할 커밋의 `e2e-ios`가 통과했는지를 조건으로 넣는다. 앱과 관계없는 커밋은 `e2e-ios`를 건너뛰므로, 그런 커밋을 배포할 때 무엇을 볼지도 함께 정한다. 시점: STATUS 로드맵 1단계의 지인 대상 테스트 배포를 준비하는 PR([ADR 0022](../adr/0022-app-e2e-required-checks.md) 후속 작업)
- Expo SDK 58의 새 패치로 올리기(2026-12-09에 expo 58.1.2, expo-router 58.0.35, expo-secure-store 58.0.4, expo-status-bar 58.0.6, react-native-screens 4.31.0이 나옴): `npx expo install --fix`로 올리고 E2E로 확인한다. 시점: PR 1-4를 병합한 직후 작은 PR로. 2026-12-09 처리했다. react-native 0.88.2도 함께 올라갔고, 온라인과 오프라인 expo-doctor가 모두 통과했다
- npm audit의 남은 22건(모두 보통):
  - 테스트 도구(jest, jest-expo) 아래의 glob 19건은 앱 번들에 들어가지 않는다. npm이 제안하는 고침은 jest를 30.4.2로, jest-expo를 56.0.0으로 바꾸는 것이고, jest-expo 56은 SDK 58이 기대하는 버전(~58.0.16)이 아니라 받지 않는다. 시점: jest-expo가 고친 glob을 쓰는 버전을 내면 `npx expo install --fix`로 받는다
  - expo, @expo/fingerprint, minimatch 3건은 npm이 expo 52로 내리라고 해서 받지 않는다(auth.md와 같은 판단). 시점: Expo가 고친 버전을 내면

