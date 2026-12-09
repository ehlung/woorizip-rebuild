#!/bin/sh
# E2E에 쓸 출시용 빌드(Release)를 만든다. JS가 앱 안에 들어가 Metro 없이 돈다.
# 쓰는 법: sh e2e/build.sh ios | android   (apps/mobile에서)
# ios, android 폴더는 expo prebuild가 만드는 생성물이라 커밋하지 않는다(.gitignore).
set -eu
platform="${1:?ios 또는 android를 주세요}"
cd "$(dirname "$0")/.."

# expo prebuild는 package.json의 ios, android 스크립트를 expo run:으로 바꾼다.
# 개발할 때 쓰는 Expo Go 스크립트를 그대로 두려고 끝나면 되돌린다.
backup="$(mktemp)"
cp package.json "$backup"
trap 'cp "$backup" package.json; rm -f "$backup"' EXIT

npx expo prebuild --platform "$platform" --clean

case "$platform" in
  ios)
    xcodebuild \
      -workspace ios/zip.xcworkspace \
      -scheme zip \
      -configuration Release \
      -sdk iphonesimulator \
      -destination 'generic/platform=iOS Simulator' \
      -derivedDataPath ios/build \
      CODE_SIGNING_ALLOWED=NO \
      -quiet
    echo "ios/build/Build/Products/Release-iphonesimulator/zip.app"
    ;;
  android)
    # 빌드할 CPU 구조. 비우면 네 가지(armeabi-v7a, arm64-v8a, x86, x86_64)를 모두 빌드해 오래 걸린다.
    # 에뮬레이터 하나만 쓸 때는 그 구조만 준다. 예: ANDROID_ARCHITECTURES=arm64-v8a (Apple Silicon), x86_64 (CI)
    arch_flag=""
    if [ -n "${ANDROID_ARCHITECTURES:-}" ]; then
      arch_flag="-PreactNativeArchitectures=$ANDROID_ARCHITECTURES"
    fi
    (cd android && ./gradlew assembleRelease --console=plain $arch_flag)
    echo "android/app/build/outputs/apk/release/app-release.apk"
    ;;
  *)
    echo "ios 또는 android를 주세요" >&2
    exit 1
    ;;
esac
