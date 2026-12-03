# 답변 업로드와 보기 작업 계획

0단계의 영상 답변 업로드, 답변 목록과 상세, 제목·요약 수정, 삭제, 반응, 분석 작업 처리(API 서버 쪽)를 만드는 계획이다. 작업하면서 정한 것과 계획에서 바뀐 것을 날짜와 함께 이 문서에 적는다.

근거 문서: [ADR 0002](../adr/0002-async-analysis.md)(비동기 분석), [ADR 0003](../adr/0003-video-upload.md)(영상 업로드), [ADR 0004](../adr/0004-failure-and-retry.md)(실패와 재시도), [ADR 0008](../adr/0008-family-authorization.md)(가족 단위 권한), [ADR 0016](../adr/0016-local-and-test.md)(테스트), [03-architecture.md](../03-architecture.md) 4장(영상 업로드)과 5장(분석 작업), [user-flows.md](../user-flows.md) C·D·E 흐름과 화면 H-01·H-04·R-01·R-02, [04-evaluation.md](../04-evaluation.md)의 A-02~A-21, A-34, A-36, A-53

## 전체 흐름

앱은 영상을 API 서버를 거치지 않고 S3에 바로 올린다. API 서버는 올릴 주소를 발급하고, 다 올렸다는 알림을 받으면 답변과 분석 작업을 저장한다. 분석은 AI 워커가 따로 하고, 답변은 분석 중에도 가족에게 보인다.

```txt
1. 앱 → API: 업로드 세션 요청 (이번 주 질문에 답하기, 또는 다시 찍기)
2. API: 구성원 확인, 다시 찍기 횟수 확인 → 업로드 주소 발급 (파일 하나, 15분, 크기와 형식 조건)
3. 앱 → S3: 영상 업로드 (진행률 표시)
4. 앱 → API: 업로드 완료 알림
5. API: S3에서 파일 확인 → 한 트랜잭션으로 답변 저장(분석 중), 이전 영상의 분석 작업 취소, 새 분석 작업 저장
6. AI 워커 → API: 분석 작업을 가져가고 결과를 보고 (AI 워커는 별도 작업)
7. 앱: 홈과 보관함에서 답변 목록, 답변 상세(영상 재생), 반응
```

## PR 나누기

| 순서 | 내용 | 평가 항목 | 상태 |
| --- | --- | --- | --- |
| 1 | 업로드: 업로드 세션과 업로드 주소 발급, 완료 확인, 답변 저장과 교체, 분석 작업 저장과 취소, 다시 찍기 하루 20회 | A-02(업로드 부분), A-07, A-10, A-20, A-21 | 완료 ([#21](https://github.com/ehlung/woorizip-rebuild/pull/21), 2026-12-03) |
| 2 | 답변 보기와 고치기: 주차별 답변 목록, 답변 상세(재생 주소), 제목·요약 수정. 보관함 질문 목록에 답변 수와 내 답변 여부 | A-34, A-36(수정), A-53 | 완료 ([#25](https://github.com/ehlung/woorizip-rebuild/pull/25), 2026-12-03) |
| 2-2 | 답변 삭제와 저장소 정리: 답변을 숨긴 뒤 삭제 작업으로 지우기(03-architecture 9장), 다시 찍기로 바뀐 이전 영상도 같은 삭제 작업으로 정리, 영상 단위 S3 경로 | A-36(삭제) | 할 일 |
| 3 | 반응: 구성원 한 명이 답변 하나에 반응 종류마다 하나씩 | | 할 일 |
| 4 | 분석 작업 처리(API 서버 쪽): 작업 가져가기와 결과 보고 내부 API, lease 만료 처리, 재시도, 늦은 결과 거르기, 결과 반영과 기본값 | A-03~A-05, A-13~A-17 | 할 일 |

AI 워커(Python, [ADR 0011](../adr/0011-ai-worker-framework.md))와 내부 API 인증([ADR 0005](../adr/0005-service-communication.md))은 이 계획 밖의 작업이다. 4번은 워커 없이 테스트에서 워커 역할을 대신해 확인한다.

## PR 1: 업로드

위 "전체 흐름"의 1~5번을 만든다.

| API | 하는 일 | 응답 |
| --- | --- | --- |
| `POST /families/{familyId}/upload-sessions` `{weekNumber}` | 이번 주 질문에 올릴 업로드 세션을 발급한다. 그 질문에 내 답변이 이미 있으면 다시 찍기다 | 201 `{sessionId, retake, upload: {url, fields: [{name, value}], expiresAt}}` |
| `POST /families/{familyId}/upload-sessions/{sessionId}/complete` | 업로드를 확인하고 답변을 저장하거나 영상을 바꾼 뒤 분석 작업을 저장한다 | 200 `{answerId, weekNumber, analysisStatus}` |

- 질문: 앱이 보고 있던 주차를 보낸다. 0단계는 이번 주 질문에만 답하므로 다른 주차면 409 `QUESTION_NOT_CURRENT`다. 월요일 오전 6시 직전에 찍기 시작해 새 질문이 배정된 뒤 올리면, 사용자가 보지 못한 질문에 답이 붙는 것을 막는다. 세션을 받은 뒤 주가 바뀌어도 그 세션은 받은 질문에 붙는다.
- 업로드 주소: 파일 하나(`uploads/{familyId}/{sessionId}.mp4`), 1바이트부터 100MB까지, `video/mp4`, 15분. 폼 필드는 순서가 있는 목록으로 준다. 앱은 순서대로 넣고 파일을 마지막에 넣는다.
- 다시 찍기 횟수: 세션을 발급할 때 그 질문에 내 답변이 있으면 다시 찍기로 표시하고 센다. 한국 시간 0시부터 센 다시 찍기 세션이 20개면 429 `RETAKE_LIMIT_EXCEEDED`다. 업로드를 시작하지 않은 세션도 센다(03-architecture 4장).
- 완료 확인: 세션 발급 후 1일 안이고 S3에 파일이 있으면 받는다. 파일의 크기와 Content-Type을 다시 본다. 파일이 없으면 409 `UPLOAD_NOT_COMPLETED`, 조건에 맞지 않으면 400 `UPLOAD_INVALID`, 1일이 지났으면 410 `UPLOAD_SESSION_EXPIRED`다.
- 완료된 파일은 S3 안에서 `videos/{familyId}/{sessionId}.mp4`로 복사한다. `uploads/`는 수명 주기 규칙으로 1일 뒤 지운다.
- 한 트랜잭션에서 세션 완료, 답변 생성 또는 영상 교체(분석 상태 `ANALYZING`, AI가 만든 제목·요약·썸네일 비우기), 이전 영상의 작업 취소(`PENDING`, `RUNNING`에서 `CANCELLED`), 새 작업(`PENDING`) 저장을 한다.
- 같은 구성원의 같은 질문에 대한 발급과 완료는 advisory lock으로 하나씩 처리한다. 이미 완료된 세션으로 다시 알리면 그 답변을 그대로 돌려준다(A-10).
- 바뀐 이전 영상은 커밋 뒤 S3에서 지운다.

| 표 (V7) | 내용 |
| --- | --- |
| `upload_sessions` | 세션 ID(UUID), 가족, 구성원, 가족 질문, 다시 찍기 여부, 업로드 키, 발급 시각, 업로드 주소 만료 시각, 완료 시각, 만들어진 답변 |
| `answers` | 가족, 가족 질문, 구성원, 영상 키, 분석 상태, 제목, 요약, 썸네일 키, 지금 분석 대상인 작업, 만든 시각, 바뀐 시각. `(member_id, family_question_id)` 유니크 |
| `analysis_jobs` | 03-architecture 5장의 작업 표 |

설정은 `woorizip.storage.bucket`, `region`, `endpoint`(테스트용 S3 호환 서버)다. 로컬은 개발용 버킷을 쓰고 `AWS_PROFILE=woorizip-dev`로 서버를 켠다. 테스트는 S3Mock 컨테이너(`adobe/s3mock`)에 앱처럼 발급받은 폼으로 올린다. S3Mock은 서명과 조건을 검사하지 않으므로(S3Mock README "Presigned URLs: Accepted but not validated"), 조건은 개발용 버킷 테스트(A-08, A-09)가 맡는다.

## PR 2: 답변 보기와 고치기

| API | 하는 일 | 응답 |
| --- | --- | --- |
| `GET /families/{familyId}/questions/{weekNumber}/answers` | 그 주차 질문의 가족 답변, 올린 순서대로(홈 H-01, 보관함 R-02) | 200 `[{answerId, author, title, summary, thumbnailUrl, analysisStatus, createdAt, mine}]` |
| `GET /families/{familyId}/answers/{answerId}` | 답변 상세(H-04) | 200 `{answerId, weekNumber, questionText, author, title, titleEdited, summary, summaryEdited, videoUrl, thumbnailUrl, analysisStatus, createdAt, updatedAt, mine}` |
| `PATCH /families/{familyId}/answers/{answerId}` `{title?, summary?}` | 작성자가 제목과 요약을 고친다 | 200 답변 상세 |
| `GET /families/{familyId}/questions` (바꿈) | 보관함 질문 목록에 질문별 답변 수와 내 답변 여부를 더한다(R-01) | 200 `[{weekNumber, text, assignedAt, answerCount, answeredByMe}]` |

- 제목은 작성자가 고친 것, AI가 만든 것, 질문 문구 순서로 채워 돌려준다(03-architecture 5장의 기본값). 요약은 없으면 비어 있다. 썸네일이 없으면 `thumbnailUrl`이 비어 있고 앱이 기본 이미지를 보여 준다.
- 재생 주소와 썸네일 주소는 서명된 읽기 주소(1시간)다. 버킷은 비공개다(ADR 0003).
- 홈의 답변 현황(답변한 구성원과 아직인 구성원)은 앱이 구성원 목록과 이 목록을 맞춰 보여 준다.
- 단건 조회와 수정은 답변 ID와 가족 ID를 함께 조건으로 걸어, 다른 가족의 답변은 없는 답변과 똑같이 404다(03-architecture 8장, A-34). 작성자가 아닌 구성원이 고치면 403 `FORBIDDEN`이다(A-36).
- 직접 고친 제목과 요약은 고친 시각을 남기고, 이후 분석 결과로 덮어쓰지 않는다(03-architecture 5장, PR 4에서 반영). 다시 찍으면 직접 고친 것도 함께 비운다.
- 목록은 답변 수와 관계없이 쿼리 수가 같아야 한다(A-53). 답변, 작성자, 질문을 한 번에 읽는다. 테스트는 Hibernate 통계로 요청 하나의 SQL 문 수를 세어 답변 1개인 가족과 3개인 가족을 비교한다. 함께 읽기가 있으면 두 가족 모두 SQL 문이 3개다. 빼면 답변 1개인 가족은 4개, 3개인 가족은 6개로 답변 수만큼 늘어 실패하는 것을 확인했다(2026-12-03).
- A-36의 삭제 부분은 PR 2-2에서 확인한다. 그때까지 A-36은 `미구현`으로 둔다.
- 표(V8): `answers`에 `title_edited_at`, `summary_edited_at`을 더한다.


## 정해야 할 것

없다. 업로드 주소를 만드는 방법은 2026-12-03에 정했다(아래 "정한 것"). 정하기까지 확인한 내용은 다음과 같다.

- 업로드 주소를 만드는 방법. ADR 0003은 크기 범위를 서명에 넣으려고 POST 방식 업로드(정책으로 조건을 거는 방식)를 정했다. 그런데 AWS SDK for Java 2.x는 POST 방식 주소를 만들어 주지 않는다. SDK 문서는 "You can generate pre-signed URLs for HTTP GET and for HTTP PUT requests."라고만 하고, POST 지원 요청([aws-sdk-java-v2#1493](https://github.com/aws/aws-sdk-java-v2/issues/1493), 2019년부터 열림)의 마지막 공식 답변(2022-04)은 "this feature is in our backlog, but we don't have a timeline for it yet."이다. 직접 서명을 만드는 방법(A)을 추천하지만, S3Mock으로는 서명과 조건이 실제로 막히는지 확인할 수 없어서, 개발용 S3 버킷에서 먼저 확인한 뒤 정한다(2026-12-02 사용자 의견). 서명 코드(`infra.storage.S3PostPolicySigner`)는 먼저 만들었다. 같은 입력을 AWS 공식 Python SDK(botocore 1.44.17)의 `generate_presigned_post`에 넣어 만든 정책과 서명값이 글자까지 같은지 단위 테스트로 확인한다(세션 토큰 있음과 없음 두 경우). 실제 버킷에서 크기 초과, 다른 형식, 다른 경로, 만료가 막히는지는 `S3PostPolicyRealBucketTest`가 확인하고, 환경 변수로 버킷 이름을 줄 때만 돈다.
  - 2026-12-03 개발용 버킷 `woorizip-dev-videos`에서 5개 모두 통과했다. 조건에 맞는 파일은 올라가고, 크기 초과는 `EntityTooLarge`, 다른 형식과 다른 경로는 `Policy Condition failed`, 만료는 `Policy expired`로 막혔다. 처음에는 응답 코드만 봤는데, 그러면 서명 오류처럼 다른 이유로 막혀도 통과하므로 S3가 돌려준 이유까지 확인하도록 고쳤다. 서명에 넣는 크기 상한을 10배로 풀면 크기 테스트가 실패하는 것도 확인했다.
  - 2026-12-03 사용자가 A로 확정했다.

## 정한 것

| 날짜 | 내용 | 이유 |
| --- | --- | --- |
| 2026-12-03 | `s3-dev-bucket`은 병합 때 push로 도는 것에 더해 매주 월요일 00:37 UTC(한국 시간 09:37)에 main에서 한 번 더 돈다 | 2026-12-02 16:26~20:51 UTC GitHub 장애("Incident with Webhooks and Actions", 영향: Webhooks, Pull Requests, Actions) 동안 PR 검사가 5~12분 늦게 시작됐고 PR #21 병합 커밋(16:46)의 push 실행은 끝내 생기지 않았다. 장애 전후의 PR #21 열기, Dependabot PR, PR #25는 바로 돌아 설정 문제는 아니다. 커밋 메시지에 건너뛰기 표시도 없었다. PR 검사는 필수라 빠지면 병합이 막혀 안전하지만, 병합 뒤에 도는 버킷 테스트는 빠지면 다음 병합까지 비므로 정기 실행으로 메운다. 정각은 실행이 밀리거나 빠질 수 있어 피했다(GitHub 문서 "Events that trigger workflows") |
| 2026-12-03 | 역할 ARN을 저장소 변수에서 저장소 비밀값(`secrets.AWS_DEV_BUCKET_TEST_ROLE_ARN`)으로 옮겼다. 계정 ID가 찍힌 첫 실행 기록은 지웠다 | 사용자 결정. 첫 실행(main, 수동 실행)의 공개 기록에 단계 입력값으로 역할 ARN이 그대로 찍혀 계정 ID가 보였다. 변수는 기록에서 가려지지 않고, `mask-aws-account-id`는 액션이 낸 출력만 가린다. GitHub 문서는 비밀값이 아닌 민감한 값은 `::add-mask::`로 가리라고 하며, 비밀값은 기록에서 가려진다. AWS 문서는 계정 ID를 "not considered secret, sensitive, or confidential information"으로 보지만, 처음에 파일에 쓰지 않으려던 이유와 맞춘다 |
| 2026-12-03 | PR 2를 둘로 나눈다. PR 2는 보기와 고치기, PR 2-2는 답변 삭제와 저장소 정리다 | 사용자 결정. 03-architecture 9장은 "0단계의 '내 답변 삭제'도 같은 삭제 작업을 쓴다"고 정했다. DB와 S3는 한 트랜잭션으로 묶을 수 없어 답변을 숨긴 뒤 삭제 작업을 남기고 재시도하며 지우는 방식이라, 삭제 작업 표와 스케줄러까지 들어가 PR이 커진다 |
| 2026-12-03 | S3 경로는 영상 단위로 둔다. 업로드 한 건(세션)마다 `families/{familyId}/videos/{sessionId}/` 아래에 원본, 재생용 영상, 썸네일을 둔다. 답변을 지우면 그 답변의 영상 경로들을, 다시 찍으면 이전 영상 경로 하나를 같은 삭제 작업으로 지운다. 03-architecture 9장의 답변 단위 경로를 바꾼다(PR 2-2에서 반영) | 사용자 결정. 첫 답변은 영상을 복사할 때 답변 ID가 아직 없다. 답변 단위 경로를 지키려면 완료 트랜잭션 안에서 답변을 먼저 만들고 그 안에서 S3 복사를 해야 해서 복사하는 동안 DB 연결과 잠금을 잡는다. 다시 찍기로 버려진 영상과 취소된 워커가 늦게 올린 파일도 경로 하나로 지울 수 있다 |
| 2026-12-03 | 다시 찍으면 작성자가 직접 고친 제목과 요약도 비운다 | 사용자 결정. PR 1에서 AI가 만든 것은 비우기로 했고, 직접 고친 것을 남길지는 PR 2에서 정하기로 했다 |
| 2026-12-03 | PR 1의 "바뀐 이전 영상은 커밋 뒤 지우고, 지우지 못하면 로그만 남긴다"는 PR 2-2에서 삭제 작업으로 바꾼다 | 03-architecture 9장이 DB와 S3를 묶을 수 없을 때 삭제 작업을 남기고 재시도하기로 정해 두었는데, PR 1의 판단이 이를 따르지 않았다. 취소된 워커가 lease 안에 늦게 올리는 파일도 남는다 |
| 2026-12-03 | 업로드 완료 알림은 세션 발급 후 1일 안이고 S3에 파일이 있으면 받는다. 업로드 주소의 만료는 15분 그대로다. 03-architecture 4장의 "만료된 세션으로는 완료를 알릴 수 없다"를 바꿨다 | 사용자 결정. ADR 0003은 "업로드 직후 앱이 꺼지면, 사용자가 다시 열기 전까지 답변이 만들어지지 않는다"고 해서, 다시 열면 답변이 만들어져야 한다. 15분으로 막으면 다음 날 앱을 연 사용자는 처음부터 다시 올려야 한다. 주소의 15분 만료는 S3가 막으므로(A-09) 완료 확인은 파일이 있는지만 보면 된다. 1일은 `uploads/` 수명 주기 규칙과 맞췄다. S3는 만든 시각에 일수를 더한 뒤 다음 날 UTC 0시로 올려 지우므로(S3 User Guide "Lifecycle rules") 발급 후 1일 안에는 파일이 남아 있다 |
| 2026-12-03 | 완료된 파일과 완료되지 않은 파일은 경로로 나눈다. 앱은 `uploads/`에 올리고, 완료 확인 때 서버가 S3 안에서 `videos/`로 복사한다. 수명 주기 규칙은 `uploads/`만 1일 뒤 지운다. 개발용 버킷에는 규칙 `expire-uncompleted-uploads`(접두사 `uploads/`, 만든 뒤 1일 만료)를 루트로 넣었다 | 사용자 결정. 03-architecture 4장이 "경로 분리 또는 객체 태그"를 구현 때 정하기로 남겼다. 태그는 업로드 폼에 태그 필드와 조건을 더해야 해서 botocore와 맞춘 서명 코드와 기준값 테스트를 다시 만들어야 한다. 복사는 S3 안에서 일어나 영상이 서버를 거치지 않는다(ADR 0003 기준 1). 완료 응답이 복사 시간만큼 늦고, 원본이 지워질 때까지 하루쯤 두 번 저장되는 것은 받아들인다 |
| 2026-12-03 | 다시 찍기 하루 20회의 "하루"는 한국 시간 0시부터다. 첫 답변을 올리기 전의 세션은 세지 않는다 | 판단. 넘었을 때 안내가 "내일 다시 해 주세요"(user-flows C)라 날짜 기준이 맞다. ADR 0004와 A-21은 "답변 하나당"이라, 답변이 생기기 전의 세션은 다시 찍기가 아니다 |
| 2026-12-03 | 업로드 세션을 요청할 때 앱이 보고 있던 주차를 보내고, 이번 주가 아니면 거부한다 | 판단. 월요일 오전 6시에 질문이 바뀌는 순간 찍고 있던 사람의 답이 보지 못한 새 질문에 붙지 않게 한다 |
| 2026-12-03 | 다시 찍으면 AI가 만든 제목, 요약, 썸네일을 비우고 새 영상의 분석을 기다린다. 바뀐 이전 영상은 커밋 뒤 지우고, 지우지 못하면 로그만 남긴다 | 판단. 이전 영상의 정리 결과는 새 영상과 맞지 않는다. 작성자가 직접 고친 제목·요약을 다시 찍기 뒤에도 남길지는 직접 고치기를 만드는 PR 2에서 정한다. 이전 영상을 남겨 두면 저장 비용이 들고, 사용자가 지우려고 다시 찍은 영상이 남는다. 지우기 실패는 드물고 남는 것은 파일 하나라 재시도 장치는 두지 않는다 |
| 2026-12-03 | 개발용 버킷 테스트는 `main`에 병합될 때 GitHub Actions(`s3-dev-bucket` 워크플로)에서 돈다. AWS에는 GitHub OIDC 공급자와 역할 `woorizip-github-dev-bucket-test`를 두었다. 역할은 이 저장소 `main` 브랜치의 워크플로만 맡을 수 있고(`sub`가 `repo:ehlung@203632853/woorizip-rebuild@1301710326:ref:refs/heads/main`), 권한은 `woorizip-dev`와 같이 개발용 버킷의 파일 올리기·읽기·지우기와 목록 보기뿐이다. 역할 ARN은 저장소 변수 `AWS_DEV_BUCKET_TEST_ROLE_ARN`에 두고, 실행 기록에서 계정 ID를 가린다(같은 날 비밀값으로 바뀜, 아래 줄) | ADR 0016("AWS에 접근하는 작업은 GitHub OIDC로 받은 임시 자격 증명만 쓴다", S3 고유 동작은 병합 뒤 확인). 이 저장소는 2026-07-15에 만들어져 OIDC 토큰의 `sub`에 소유자와 저장소의 ID가 들어간다(GitHub 문서 "Configuring OpenID Connect in Amazon Web Services", 저장소의 OIDC 설정 `use_immutable_subject: true`). 콘솔의 GitHub 역할 마법사는 이전 형식으로 조건을 만들 수 있어 신뢰 정책을 직접 썼다. 공개 저장소라 실행 기록을 누구나 볼 수 있는데, `configure-aws-credentials`는 기본으로 계정 ID를 가리지 않는다(action.yml `mask-aws-account-id`) |
| 2026-12-03 | 업로드 주소는 POST 방식 정책 서명을 직접 만들어 발급한다(`infra.storage.S3PostPolicySigner`, 위 "정해야 할 것"의 A) | 사용자 결정. AWS SDK for Java 2.x가 POST 방식 주소를 만들어 주지 않는다. 서명값은 botocore와 글자까지 같고, 실제 S3에서 크기, 형식, 경로, 만료 조건이 지켜지는 것을 확인했다(A-08, A-09 통과) |
| 2026-12-03 | 개발용 S3 버킷은 사용자의 기존 AWS 계정에 `woorizip-dev-videos`(서울 리전, 범용 버킷, 글로벌 네임스페이스)로 만든다. 퍼블릭 액세스 차단, ACL 비활성화, SSE-S3 암호화는 기본값 그대로 둔다. 2026-12-01에는 "개발용 버킷과 AWS 계정 구성은 ADR 0017과 함께 정한다"고 했는데, 개발용 버킷만 먼저 정했다. 운영 계정과 배포는 그대로 ADR 0017에서 정한다 | 버킷 확인 테스트(A-08, A-09)가 업로드 방식 결정을 막고 있어서 배포 형태보다 먼저 필요하다. 이 계정은 무료 플랜이라 2027-02-12(또는 크레딧을 다 쓸 때)에 닫히고, 90일 안에 유료 플랜으로 올리지 않으면 계정과 내용이 지워진다(AWS Free Tier FAQ, AWS Billing 문서 "free account plan"). 버킷에는 잃어도 되는 테스트 파일만 둔다. 글로벌 네임스페이스를 고른 것은 서명 코드가 botocore와 맞춰 본 주소 형식(`{bucket}.s3.{region}.amazonaws.com`)을 그대로 쓰기 위해서다 |
| 2026-12-03 | 로컬에서는 IAM 사용자 `woorizip-dev`로 `aws login`(AWS CLI 2.32.0 이상)을 써서 임시 자격 증명을 받는다. 이 사용자는 콘솔 로그인과 MFA를 쓰고, 권한은 이 버킷의 객체 올리기·읽기·지우기와 목록 보기(인라인 정책 `woorizip-dev-videos-bucket`), `SignInLocalDevelopmentAccess`만 준다. 테스트는 SDK의 `signin` 모듈로 이 자격 증명을 읽는다 | 사용자 결정. ADR 0016은 로컬에 "짧게 사는 로그인 자격 증명(IAM Identity Center 등)"을 쓰기로 했다. IAM Identity Center를 계정 하나에서 쓰는 account instance는 "do not support permission sets and therefore do not support access to AWS accounts"(IAM Identity Center 문서)라 쓸 수 없다. organization instance를 쓰려고 AWS Organizations에 들어가면 무료 플랜이 유료 플랜으로 자동으로 바뀐다(AWS Billing 문서). `aws login`은 콘솔 로그인으로 임시 자격 증명을 받고 CLI와 SDK가 최대 12시간까지 자동으로 갱신한다(AWS CLI 문서, AWS SDKs and Tools 참조 문서). Java SDK는 프로필에 `login_session`이 있으면 `signin` 모듈을 찾는다(SDK 소스 `ProfileCredentialsUtils`). 루트로도 `aws login`을 쓸 수 있지만, 모든 권한이 있는 계정이라 일상 작업에는 쓰지 않는다(판단) |
| 2026-12-02 | 반응은 ❤️ 좋아요, 😂 웃겨요, 🥹 뭉클해요, 👏 대단해요 네 가지로 시작한다. 한 구성원은 한 답변에 종류마다 하나씩 남길 수 있다(같은 반응은 한 번). 서버는 종류 이름(`LOVE` 등)으로 저장한다 | 사용자 결정. 문서에 있던 "구성원당 답변 하나에 반응 하나"는 초기 설계안(2026-09-29)에서 들어왔고 이유가 적혀 있지 않았다. 하나로 막을 이유는 약하고, 같은 반응을 여러 번 누르게 하면 반응 수가 "몇 명"이 아니라 "몇 번"이 되고 1단계 반응 알림도 쌓인다. 종류 이름으로 저장하면 나중에 이모티콘을 늘릴 때(product-ideas의 참여 보상) 종류만 더하면 된다 |
| 2026-12-01 | 테스트는 S3 기본 동작을 S3Mock으로 확인하고, 업로드 주소의 조건과 만료(A-08, A-09)는 개발용 S3 버킷이 생긴 뒤 확인한다 | ADR 0016. 개발용 버킷과 AWS 계정 구성은 ADR 0017과 함께 정한다 |

## 남은 일

- A-20의 "마지막 영상만 분석된다"는 이번 PR에서 이전 작업 취소, 새 작업 대기, 답변 하나에 진행 중인 작업은 하나라는 DB 제약으로 확인했다. 워커가 취소된 작업을 가져가지 않는 것은 작업 가져가기를 만드는 PR 4의 테스트에서 다시 확인한다
- 분석 작업 표(`AnalysisJob`)를 `analysis/` 패키지로 옮기기: 03-architecture 11장은 분석 작업 표를 `analysis/`에 두는데 PR 1은 `answer/domain`에 두었다. 시점: 분석 작업 처리 PR(4번)에서 `analysis/`를 만들 때
- 운영 서버의 IAM 역할 권한(이 버킷의 읽기, 쓰기(복사), 지우기)과 운영 버킷의 수명 주기 규칙: 운영 계정과 배포 형태가 정해져야 만들 수 있다. 시점: ADR 0017
- 비밀값으로 바꾼 `s3-dev-bucket`이 main에서 도는지 확인: 역할은 `main`의 워크플로만 맡을 수 있어 PR에서는 돌려 볼 수 없다. 업로드 PR(1번) 병합 뒤 첫 실행은 수동 실행으로 성공했다(2026-12-03). 그때 병합 커밋의 push로는 `api`, `secret-scan`, `s3-dev-bucket` 모두 시작되지 않았다. 시점: 이 PR을 병합한 직후
- A-12(720p 3분 영상이 100MB 미만인지)와 비트레이트 상한: 실제 기기로 찍어 재야 한다. 시점: 앱 촬영 화면 PR. 그때까지 업로드 크기 상한은 ADR 0003 기준인 100MB로 둔다

## 이번에 하지 않는 것

앱 화면, AI 워커, 내부 API 인증(ADR 0005), 분석 완료·실패 푸시 알림(푸시 알림 PR), 늦은 답변과 댓글(1단계), 썸네일 고르기와 다시 분석(1단계)
