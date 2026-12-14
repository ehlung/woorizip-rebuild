#!/bin/sh
# 출시용 빌드의 네이티브 부분을 가리키는 키를 출력한다. 키가 같으면 build.sh가 이전 네이티브 빌드를 다시 쓰고
# JS 번들만 새로 넣는다(docs/plans/app.md의 PR 2-1).
# 쓰는 법: sh e2e/native-key.sh ios | android   (apps/mobile에서)
#
# 키에 넣는 것
# - Expo fingerprint: 네이티브 패키지와 버전, 로컬 모듈의 네이티브 코드, app.json 설정, package.json의 scripts.
#   build.sh가 prebuild 동안 package.json의 scripts를 바꾸므로 빌드 전에 계산한다.
# - 빌드 스크립트: 빌드 방법이 바뀌면 다시 빌드한다.
# - 빌드 도구: iOS는 Xcode 버전, Android는 JDK 버전과 빌드할 CPU 구조.
# - Android만 이미지·글꼴 폴더와 lockfile: Android는 이미지와 글꼴이 APK의 리소스로 컴파일되어 JS만 바꿀 수 없다.
#   build.sh가 리소스를 비교해 다르면 전체 빌드하지만, 키가 같으면 CI 캐시를 덮어쓸 수 없어 매번 전체 빌드가 된다.
#   그래서 리소스가 바뀔 만한 것(앱의 assets, 패키지 버전)이 바뀌면 키도 바뀌게 한다.
set -eu
platform="${1:?ios 또는 android를 주세요}"
cd "$(dirname "$0")/.."

# Android E2E 빌드는 평문 http를 허용하는 설정으로 빌드한다(app.config.js, build.sh). fingerprint는 app.config.js를 거친
# 설정으로 계산하므로, build.sh와 같은 값을 켜야 이 설정이 키에 들어간다.
if [ "$platform" = android ]; then
  export E2E_ALLOW_CLEARTEXT=1
fi

fingerprint="$(npx @expo/fingerprint fingerprint:generate --platform "$platform" \
  | node -e "let s='';process.stdin.on('data',d=>s+=d).on('end',()=>console.log(JSON.parse(s).hash))")"

case "$platform" in
  ios)
    tools="$(xcodebuild -version)"
    inputs="e2e/build.sh e2e/native-key.sh e2e/hash-paths.js"
    ;;
  android)
    tools="$(java -version 2>&1 | head -n 1) ${ANDROID_ARCHITECTURES:-all}"
    inputs="e2e/build.sh e2e/native-key.sh e2e/hash-paths.js assets ../../package-lock.json"
    ;;
  *)
    echo "ios 또는 android를 주세요" >&2
    exit 1
    ;;
esac

# shellcheck disable=SC2086 # inputs는 공백으로 나눈 경로 목록이다.
rest="$(printf '%s\n' "$tools" | node e2e/hash-paths.js - $inputs | cut -c1-16)"
echo "$platform-$fingerprint-$rest"
