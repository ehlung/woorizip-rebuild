# 우리.zip

매주 하나의 질문에 영상으로 답하며, 떨어져 사는 가족의 얼굴과 목소리, 그리고 이야기를 함께 쌓아 가는 가족 기록 앱입니다.

> 2025 창의설계경진대회 **대상(1등)** 수상작

우리.zip은 캡스톤 디자인 프로젝트로 시작해 2025 창의설계경진대회에서 대상을 받았습니다. 이 저장소는 대회에서 선보인 서비스를 실제 가족이 매주 쓰는 서비스로 완성하기 위해 다시 만드는 리빌드 프로젝트입니다.

리빌드는 기존 구현을 분석해 보완할 점을 찾는 데서 시작했습니다. 문제마다 해결 방법을 비교해 결정 과정을 기록했고, 이 결정대로 만든 뒤 실사용자의 피드백으로 다시 확인합니다.

원본 프로젝트: [Frontend](https://github.com/Capstone-3Team/WooriZip-FE) · [Backend](https://github.com/Capstone-3Team/WooriZip-BE) · [AI](https://github.com/Capstone-3Team/WooriZip-AI)

<br>

## 서비스 소개

### 배경

일과 결혼으로 가족이 여러 곳에 흩어져 살면서, 서로의 일상을 나눌 기회는 점점 줄어듭니다. 명절에 잠깐 얼굴을 보는 것이 전부가 되고, 부모님과 조부모님의 목소리와 말투, 살아온 이야기는 어디에도 남지 않은 채 시간이 흐릅니다.

우리.zip은 가족이 부담 없이 서로의 이야기를 나누고, 그 순간을 영상으로 남겨 언제든 다시 꺼내 볼 수 있게 합니다.

### 주요 기능

#### 1. 매주 도착하는 가족 질문

무슨 이야기를 해야 할지 고민하지 않아도 됩니다. 매주 가족 모두에게 같은 질문이 도착해, 평소에 묻지 못했던 이야기를 자연스럽게 꺼낼 수 있습니다.

#### 2. 영상으로 남기는 답변

글을 쓰는 대신 휴대폰 카메라 앞에서 말로 답합니다. 최대 3분 영상에 표정과 목소리가 그대로 담겨, 사진이나 글로는 남지 않는 그 사람다움을 기록합니다.

#### 3. AI가 정리하는 기록

영상을 올리면 AI가 내용을 듣고 제목과 요약을 쓰고, 가장 잘 나온 장면을 골라 썸네일로 만듭니다. 올린 뒤에는 앱을 닫아도 되고, 정리가 끝나면 알림으로 알려 줍니다.

#### 4. 주차별 보관함

지난 질문과 가족의 답변이 주차별로 차곡차곡 쌓입니다. 시간이 지날수록 우리 가족만의 이야기 보관함이 됩니다.

#### 5. 누구나 쓰기 쉬운 화면

글자, 버튼, 간격이 함께 커지는 화면 크기 3단계를 제공합니다. 연세가 많은 가족도 혼자 답변을 찍고 가족의 이야기를 볼 수 있습니다.

### 이용 흐름

1. 가족 공간을 만들고 초대 코드로 가족을 초대합니다.
2. 매주 새 질문이 도착하면 알림을 받습니다.
3. 질문에 대한 답을 영상으로 찍어 올립니다.
4. AI가 제목, 요약, 썸네일을 만들어 기록을 정리합니다.
5. 가족의 답변을 보고 반응을 남깁니다.
6. 지난 기록은 보관함에서 주차별로 다시 봅니다.

<br>

## 기술 구성

```mermaid
flowchart LR
    app["앱 (Expo)"]
    api(("API 서버<br/>(Spring Boot)"))
    worker(("AI 워커<br/>(Python)"))
    db[("PostgreSQL")]
    s3[("S3")]
    ext["외부 AI<br/>(STT, 요약)"]

    app -- "요청" --> api
    app -- "영상 업로드·재생" --> s3
    api -- "읽기·쓰기" --> db
    worker -- "작업 요청, 결과 보고" --> api
    s3 -- "영상" --> worker
    worker -- "오디오, transcript" --> ext
```

| 영역 | 기술 |
| --- | --- |
| 앱 | Expo, React Native, TypeScript |
| API 서버 | Spring Boot, PostgreSQL, Flyway |
| AI 워커 | Python (STT, 요약 제공자는 평가 중) |
| 인프라 | AWS S3, Parameter Store, GitHub Actions |

<br>

## 문서

| 문서 | 내용 |
| --- | --- |
| [기존 프로젝트 분석](docs/01-legacy-analysis.md) | 기존 구현에서 찾은 보완할 점과 근거 |
| [도메인과 문제 정의](docs/02-domain-and-problem.md) | 서비스가 풀려는 문제, 조건, 기능 단계 |
| [결정 기록 (ADR)](docs/adr/) | 문제마다 무엇을 왜 골랐는지 |
| [아키텍처](docs/03-architecture.md) | 구성 요소, 흐름, 상태 |
| [평가 기준](docs/04-evaluation.md) | 결정이 맞았는지 확인하는 기준 |
| [사용자 흐름](docs/user-flows.md) | 앱의 흐름과 화면 |
| [현황](docs/STATUS.md) | 진행 상태와 로드맵 |
| [작업 계획](docs/plans/) | 작업 단위별 순서, 정한 것, 계획과 달라진 것 |

<br>

## 진행 상황

설계 문서를 마치고 첫 버전(MVP)을 구현하고 있습니다. 2026년 안에 첫 테스트 배포를 하고, 실사용자의 피드백을 반영해 정식 출시까지 진행합니다.

```bash
npm install                                 # 의존성 설치 (Node 24, .nvmrc)
cd infra && docker compose up -d && cd ..   # 로컬 PostgreSQL
cp apps/mobile/.env.example apps/mobile/.env   # 앱이 요청을 보낼 API 서버 주소 (처음 한 번)
npm run mobile:start                        # 모바일 앱

# API 서버 (JDK 25 필요)
apps/api/gradlew -p apps/api bootRun --args='--spring.profiles.active=local'
apps/api/gradlew -p apps/api test           # 테스트 (Docker 필요). API 명세 파일도 새로 씁니다

# 앱용 API 클라이언트
npm run generate --workspace @woorizip/api-client
```

모바일 앱은 Expo SDK 58이고, 개발용 빌드(expo-dev-client)로 엽니다. `npm run mobile:start`는 개발용 빌드에 붙는 개발 서버를 켜므로, 시뮬레이터나 휴대폰에 개발용 빌드를 처음 한 번 설치해 둡니다. 휴대폰에서 열 때는 컴퓨터와 같은 Wi-Fi에 두고, `apps/mobile/.env`의 서버 주소를 이 컴퓨터의 IP로 바꿉니다. 개발 중에는 시작 화면과 홈의 "컴포넌트 미리보기"에서 공통 컴포넌트를 작게, 보통, 크게로 바꿔 가며 볼 수 있고, "녹화 형식 확인"에서 녹화 설정별 파일을 만들어 볼 수 있습니다.

```bash
cd apps/mobile
npx expo run:ios                 # iOS 시뮬레이터에 개발용 빌드 설치 (Xcode 필요)
npx expo run:ios --device        # 연결한 iPhone에 개발용 빌드 설치
npx expo start --go              # 개발용 빌드 대신 Expo Go로 열기 (녹화본을 mp4로 옮기는 모듈은 없음)
```

iPhone에 처음 설치할 때는 다음을 한 번 해 둡니다. 무료 Apple 계정(Personal Team)으로도 설치할 수 있습니다.

1. iPhone을 케이블로 연결하고 iPhone에서 "이 컴퓨터를 신뢰"를 누릅니다.
2. iPhone의 설정 > 개인정보 보호 및 보안 > 개발자 모드를 켭니다(재시동).
3. `npx expo run:ios --device`가 만든 `ios/zip.xcworkspace`를 Xcode로 열고, Signing & Capabilities의 Team에서 자기 Apple 계정(Personal Team)을 고릅니다. Xcode가 Documents 폴더를 읽지 못하면 macOS 설정 > 개인정보 보호 및 보안 > 파일 및 폴더에서 Xcode를 허용합니다.
4. 다시 `npx expo run:ios --device`를 실행합니다. 서명할 때 키체인 암호(Mac 로그인 암호)를 물으면 "항상 허용"을 누릅니다.
5. 설치된 앱이 열리지 않으면 iPhone의 설정 > 일반 > VPN 및 기기 관리에서 개발자 앱을 신뢰합니다.

같은 `ios` 폴더로 E2E용 출시용 빌드를 한 뒤 개발용 빌드를 하면, 미리 빌드된 React Native 묶음이 출시용으로 남아 빌드가 실패하거나 앱이 바로 꺼집니다. 이때는 `apps/mobile/ios`를 지우고 다시 설치합니다. `app.json`의 플러그인 설정을 바꿨을 때도 Xcode를 닫고 `ios`를 지운 뒤 다시 설치합니다. 이유는 [앱 화면 작업 계획](docs/plans/app.md)의 정한 것에 있습니다.

앱을 고친 뒤에는 CI와 같은 검사를 돌립니다.

```bash
npm run typecheck --workspace @woorizip/design-tokens   # 디자인 토큰 타입 검사
npm run typecheck --workspace @woorizip/api-client      # API 클라이언트 타입 검사
npm run typecheck --workspace @woorizip/core            # 쿼리 키와 오류 표 타입 검사
npm run typecheck --workspace @woorizip/mobile          # 앱 타입 검사
npm run lint --workspace @woorizip/mobile               # 린트 (색상 값, 간격 숫자 직접 쓰기 금지)
npm test --workspace @woorizip/mobile                   # 앱과 공유 패키지 테스트
npm run doctor --workspace @woorizip/mobile             # Expo SDK와 패키지 버전 확인 (Expo의 새 패치도 알려 줌. CI는 EXPO_OFFLINE=1로 설치된 SDK 기준만 봄)
```

E2E 테스트는 Maestro로 출시용 빌드(Release)를 시뮬레이터나 에뮬레이터에 설치해 돌립니다. 처음 한 번 도구를 설치합니다. Android 빌드는 JDK 17로 합니다.

```bash
brew tap mobile-dev-inc/tap
brew trust --formula mobile-dev-inc/tap/maestro
brew install mobile-dev-inc/tap/maestro         # Maestro (Java 17 이상 필요)
brew install cocoapods                           # iOS 빌드
brew install --cask android-commandlinetools     # Android SDK 명령줄 도구

# Android SDK 위치와 JDK. 셸 설정(~/.zshrc 등)에 넣어 둡니다.
export ANDROID_HOME="$HOME/Library/Android/sdk"
export JAVA_HOME="$(/usr/libexec/java_home -v 17)"
export PATH="$PATH:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator"
sdkmanager --sdk_root="$ANDROID_HOME" --licenses
sdkmanager --sdk_root="$ANDROID_HOME" "cmdline-tools;latest" "platform-tools" "emulator" "platforms;android-37.0" \
  "build-tools;36.0.0" "system-images;android-34;google_apis;arm64-v8a"
# 에뮬레이터는 SDK 안의 avdmanager로 만듭니다. Homebrew의 avdmanager는 이 SDK의 이미지를 찾지 못했습니다.
"$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd -n woorizip-api34 \
  -k "system-images;android-34;google_apis;arm64-v8a" -d pixel_7
emulator -avd woorizip-api34                     # 에뮬레이터 켜기
```

```bash
cd apps/mobile
sh e2e/build.sh ios                              # iOS 시뮬레이터용 출시용 빌드
xcrun simctl install booted ios/build/Build/Products/Release-iphonesimulator/zip.app
ANDROID_ARCHITECTURES=arm64-v8a sh e2e/build.sh android   # Android 출시용 빌드 (APK, 에뮬레이터 구조만)
adb install -r android/app/build/outputs/apk/release/app-release.apk
maestro test e2e/flows                           # 켜져 있는 시뮬레이터나 에뮬레이터에서 서버 없이 도는 흐름 실행
```

빌드할 때 `E2E_NATIVE_CACHE`에 폴더를 주면(예: `E2E_NATIVE_CACHE=/tmp/e2e-ios sh e2e/build.sh ios`), 처음에는 전체 빌드를 해서 그 폴더에 두고, 다음부터는 네이티브 코드가 그대로일 때 보관한 빌드에 JS만 새로 넣습니다. CI가 이 방식으로 빌드 시간을 줄입니다. 네이티브 코드가 그대로인지 가리는 기준은 [앱 화면 작업 계획](docs/plans/app.md)의 PR 2-1에 있습니다.

`e2e/flows`의 흐름은 서버 없이 돕니다. 로그인처럼 서버가 필요한 흐름은 `e2e/server-flows`에 있고 Android 에뮬레이터에서만 돌립니다. 로컬 PostgreSQL과 API 서버를 켜 두고, E2E 계정을 만든 뒤 에뮬레이터용 서버 주소로 빌드합니다. 계정 값은 `MAESTRO_`로 시작하는 환경 변수로 주며, 계정 스크립트와 Maestro 흐름이 같은 값을 읽습니다.

```bash
cd infra && docker compose up -d && cd ..
# 서버 로그를 파일로 남깁니다. local 프로필은 가입 인증 코드를 메일 대신 이 로그에 씁니다.
JAVA_HOME="$(/usr/libexec/java_home -v 25)" apps/api/gradlew -p apps/api bootRun --args='--spring.profiles.active=local' > /tmp/woorizip-api.log 2>&1 &

cd apps/mobile
export MAESTRO_E2E_EMAIL=e2e-login@woorizip.test MAESTRO_E2E_PASSWORD=e2e-password MAESTRO_E2E_NICKNAME=곰돌이
API_LOG=/tmp/woorizip-api.log node e2e/create-account.js   # 서버가 뜨기를 기다려 가입 API로 계정을 만듭니다. 이미 있으면 건너뜁니다
EXPO_PUBLIC_API_URL=http://10.0.2.2:8080 ANDROID_ARCHITECTURES=arm64-v8a sh e2e/build.sh android
adb install -r android/app/build/outputs/apk/release/app-release.apk
maestro test e2e/flows e2e/server-flows
```

에뮬레이터 안에서 이 컴퓨터는 `10.0.2.2`입니다. Android는 출시용 빌드에서 평문 http를 막으므로, `e2e/build.sh`가 Android E2E 빌드에서만 평문 http를 허용합니다(`app.config.js`). 이 설정은 빌드 스크립트가 만든 `apps/mobile/android` 폴더에 남으므로, E2E 빌드 뒤에 다른 Android 빌드를 할 때는 먼저 `npx expo prebuild --platform android --clean`으로 폴더를 다시 만듭니다. 계정 스크립트는 이 컴퓨터의 서버(localhost, 127.0.0.1, 10.0.2.2)만 부릅니다.

CI는 앱이나 서버가 바뀐 PR마다 Android 에뮬레이터에서 두 폴더의 흐름을 돌리고, 통과해야 병합할 수 있습니다. 이때 PostgreSQL과 API 서버도 함께 띄웁니다. iOS 시뮬레이터에서는 서버 없이 도는 흐름만 main에 병합된 뒤에 돌고, GitHub Actions에서 `e2e` workflow를 직접 실행(Run workflow)해 돌릴 수도 있습니다([ADR 0022](docs/adr/0022-app-e2e-required-checks.md)).

로컬(`local` 프로필)은 메일을 실제로 보내지 않습니다. 가입 인증 코드와 비밀번호 재설정 코드는 API 서버 로그의 "가짜 메일 발송"에서 확인합니다.

영상 업로드는 로컬에서도 개발용 S3 버킷을 씁니다. AWS CLI(2.32.0 이상)로 로그인한 뒤 같은 프로필로 서버를 켭니다. 로그인하지 않아도 서버는 켜지고, 업로드 요청만 실패합니다. 개발용 버킷과 계정은 [답변 작업 계획](docs/plans/answers.md)에 있습니다.

```bash
aws login --profile woorizip-dev
AWS_PROFILE=woorizip-dev apps/api/gradlew -p apps/api bootRun --args='--spring.profiles.active=local'
```

서버 API를 바꾸면 API 서버 테스트와 클라이언트 생성을 다시 실행하고, 바뀐 명세(`packages/api-client/openapi.json`)와 생성된 코드를 함께 커밋합니다. 커밋된 명세나 클라이언트가 서버와 다르면 CI가 실패합니다.

<br>

## 개발 환경 준비

커밋에 비밀값이 들어가지 않도록, 커밋할 때마다 gitleaks로 검사합니다. 저장소를 처음 받으면 gitleaks를 설치하고 저장소의 git hook을 연결합니다.

```bash
brew install gitleaks                       # macOS. 다른 OS는 https://github.com/gitleaks/gitleaks 참고
git config core.hooksPath .githooks         # 커밋 전 검사 연결
```

GitHub에서도 모든 PR과 `main`에 대해 같은 검사를 실행합니다.
