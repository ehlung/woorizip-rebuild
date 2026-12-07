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
| 1-3 | 데이터 기반: 공통 HTTP 계층, 토큰 저장(SecureStore), 401이면 재발급을 한 번만, TanStack Query, 오류 코드를 화면 처리로 바꾸는 표, 불러오기 실패를 공통 오류 상태로 보여 주는 장치 | A-27, A-29, A-45, A-77 | 할 일 |
| 1-4 | E2E 도구: Maestro, 앱이 켜지는 첫 흐름, iOS 시뮬레이터와 Android 에뮬레이터에서 도는 CI | | 할 일 |
| 2 | 녹화 형식 실기기 확인: 개발용 화면에서 3분 녹화, 파일의 해상도·코덱·컨테이너·크기를 iPhone에서 확인 | A-12, A-30(iOS) | 할 일 |
| 3 | 가입·로그인·비밀번호 재설정(화면 A-01~A-06, A-12~A-15) | A-76 | 할 일 |
| 4 | 가족 만들기·참여·초대 코드 공유·가족 탭(화면 A-07~A-09, A-11, F-01) | | 할 일 |
| 5 | 홈·답변 상세·반응·제목과 요약 고치기·삭제(화면 H-01, H-04), 분석 중 polling | A-06(polling) | 할 일 |
| 6 | 촬영·업로드·다시 올리기(화면 H-02, H-03), 녹화본 보존, 백그라운드 업로드 | A-18, A-31 | 할 일 |
| 7 | 보관함(화면 R-01, R-02) | | 할 일 |
| 8 | 내 정보·화면 크기 바꾸기·로그아웃·회원 탈퇴(화면 M-01, M-03, M-07, M-09) | | 할 일 |
| 9 | 푸시: 알림 권한, 기기 토큰 등록과 해제, 알림을 눌러 화면 열기 | A-06(푸시), A-32 | 할 일 |

가입부터 답변까지 도는 E2E 시나리오(A-01)는 PR 3부터 흐름이 생길 때마다 늘린다. A-01의 "AI 제목·요약·썸네일 확인"은 AI 워커가 생긴 뒤에 이어 붙인다.

## 실기기와 외부 조건

| 대상 | 지금 | 확인하는 것 | 시점 |
| --- | --- | --- | --- |
| iPhone 실기기 | 있음 | 녹화 형식(A-30), 백그라운드 업로드(A-31) | PR 2, PR 6. Xcode로 로컬 개발용 빌드를 만들면 유료 계정 없이 설치할 수 있다(Expo 문서 "Development builds introduction") |
| 유료 Apple Developer 계정 | 2027년 1월 초 가입 예정 | iOS 푸시 인증서, 알림을 눌러 화면 열기(A-32) | 계정이 생긴 뒤 PR 9의 실기기 확인. 인증서를 만들려면 유료 계정이 필요하다(Expo 문서 "Push notifications setup") |
| Android 실기기 | 없음 | 녹화 형식(A-30 Android), Android 푸시 | Android 폰을 쓸 수 있게 된 뒤. 그전에는 화면과 E2E를 Android 에뮬레이터에서 확인한다 |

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

## 남은 일

- 기기 글자 배율 상한: 1.3은 임시 값이다. 크게 단계에서 기기 글자 크기를 가장 크게 해도 화면이 깨지지 않는지 iPhone 실기기로 보고 정한다. 시점: PR 2(녹화 형식 실기기 확인)
- 화면 크기 단계를 계정에 저장(A-76): 가입 중 고르기는 PR 3, 내 정보에서 바꾸기는 PR 8에서 한다. 계정 설정을 저장하는 서버 API도 그때 더한다
- 배치 토큰(ADR 0015의 `layout.gridColumns` 등): 단계마다 칸 수가 달라지는 화면이 아직 없어 만들지 않았다. 시점: PR 7(보관함)
- 그림자와 움직임 토큰(03-architecture 10장): 지금 공통 컴포넌트는 쓰지 않는다. 시점: 그림자나 움직임을 처음 쓰는 화면 PR
- npm audit의 남은 22건(모두 보통):
  - 테스트 도구(jest, jest-expo) 아래의 glob 19건은 앱 번들에 들어가지 않는다. npm이 제안하는 고침은 jest를 30.4.2로, jest-expo를 56.0.0으로 바꾸는 것이고, jest-expo 56은 SDK 58이 기대하는 버전(~58.0.16)이 아니라 받지 않는다. 시점: jest-expo가 고친 glob을 쓰는 버전을 내면 `npx expo install --fix`로 받는다
  - expo, @expo/fingerprint, minimatch 3건은 npm이 expo 52로 내리라고 해서 받지 않는다(auth.md와 같은 판단). 시점: Expo가 고친 버전을 내면

