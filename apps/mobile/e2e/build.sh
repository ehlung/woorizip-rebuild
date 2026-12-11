#!/bin/sh
# E2E에 쓸 출시용 빌드(Release)를 만든다. JS가 앱 안에 들어가 Metro 없이 돈다.
# 쓰는 법: sh e2e/build.sh ios | android   (apps/mobile에서)
# ios, android 폴더는 expo prebuild가 만드는 생성물이라 커밋하지 않는다(.gitignore).
#
# E2E_NATIVE_CACHE에 폴더를 주면 네이티브 빌드를 다시 쓴다(docs/plans/app.md의 PR 2-1).
# - 폴더의 key가 native-key.sh의 출력과 같으면 보관한 앱에 JS 번들만 새로 만들어 넣는다.
# - 다르거나 비었으면 전체 빌드를 하고 결과를 그 폴더에 둔다. CI는 이 폴더를 actions/cache로 복원하고 저장한다.
set -eu
platform="${1:?ios 또는 android를 주세요}"
cd "$(dirname "$0")/.."

# Android E2E는 에뮬레이터에서 컴퓨터의 API 서버를 평문 http(http://10.0.2.2:8080)로 부른다. 이 빌드에서만 평문 http를
# 허용한다(app.config.js, docs/plans/app.md PR 3-1). native-key.sh도 같은 값으로 키를 계산한다.
if [ "$platform" = android ]; then
  export E2E_ALLOW_CLEARTEXT=1
fi

ios_products=ios/build/Build/Products/Release-iphonesimulator
android_apk=android/app/build/outputs/apk/release/app-release.apk
android_res=android/app/build/generated/res/react/release
android_bundle=android/app/build/generated/assets/react/release/index.android.bundle

cache="${E2E_NATIVE_CACHE:-}"
key=""
reuse=false
if [ -n "$cache" ]; then
  case "$cache" in /*) ;; *) cache="$PWD/$cache" ;; esac
  # prebuild가 package.json을 바꾸기 전에 계산한다(native-key.sh).
  key="$(sh e2e/native-key.sh "$platform")"
  if [ -f "$cache/key" ] && [ "$(cat "$cache/key")" = "$key" ]; then
    reuse=true
  fi
fi

# expo prebuild는 package.json의 ios, android 스크립트를 expo run:으로 바꾼다.
# 개발할 때 쓰는 스크립트를 그대로 두려고 끝나면 되돌린다.
work="$(mktemp -d)"
cp package.json "$work/package.json"
trap 'cp "$work/package.json" package.json; rm -rf "$work"' EXIT

# Xcode의 "Bundle React Native code and images" 단계를 Xcode가 주는 것과 같은 값으로 돌린다. 단계 스크립트를 생성된
# 프로젝트 파일에서 그대로 꺼내므로 전체 빌드 때와 같은 명령(expo export:embed, hermesc)이 돈다. hermesc는 빌드에 쓴
# Pods의 것을 보관해 두고 쓴다. npm의 hermes-compiler와는 다른 파일이고, react-native-xcode.sh 주석이 CocoaPods
# 빌드는 Pods의 것을 써야 한다고 한다.
bundle_ios() {
  plutil -convert json -o - ios/zip.xcodeproj/project.pbxproj | node -e "
    let s = '';
    process.stdin.on('data', (d) => (s += d)).on('end', () => {
      const phase = Object.values(JSON.parse(s).objects).find(
        (o) => o.isa === 'PBXShellScriptBuildPhase' && o.name === 'Bundle React Native code and images',
      );
      if (!phase) throw new Error('번들 단계를 찾지 못했습니다');
      process.stdout.write(phase.shellScript);
    });" > "$work/bundle-phase.sh"
  CONFIGURATION=Release PLATFORM_NAME=iphonesimulator \
    CONFIGURATION_BUILD_DIR="$PWD/$ios_products" UNLOCALIZED_RESOURCES_FOLDER_PATH=zip.app \
    PROJECT_DIR="$PWD/ios" SRCROOT="$PWD/ios" HERMES_CLI_PATH="$cache/hermesc" \
    /bin/sh "$work/bundle-phase.sh"
}

# 보관한 APK의 JS 번들만 바꾸고 다시 정렬하고 서명한다. 원래 APK처럼 번들은 압축하지 않고 넣고(-0), 서명도 원래처럼
# v2만 쓴다(apksigner verify로 확인). 서명 키는 prebuild가 만든 출시용 빌드의 서명 설정과 같은 개발용 키다
# (android/app/build.gradle의 signingConfigs.debug).
repack_android() {
  sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
  build_tools="$sdk/build-tools/$(ls "$sdk/build-tools" | sort -V | tail -n 1)"
  mkdir -p "$work/assets" "$(dirname "$android_apk")"
  cp "$cache/app-release.apk" "$work/app.apk"
  cp "$android_bundle" "$work/assets/index.android.bundle"
  (cd "$work" && zip -q -0 -X app.apk assets/index.android.bundle)
  "$build_tools/zipalign" -p -f 4 "$work/app.apk" "$work/aligned.apk"
  "$build_tools/apksigner" sign --ks android/app/debug.keystore \
    --ks-pass pass:android --ks-key-alias androiddebugkey --key-pass pass:android \
    --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled false \
    --out "$android_apk" "$work/aligned.apk"
}

case "$platform" in
  ios)
    if [ "$reuse" = true ]; then
      # 번들 단계가 읽는 ios 폴더만 만든다. hermesc를 보관해 두었으므로 pod 설치는 하지 않는다.
      npx expo prebuild --platform ios --clean --no-install
      mkdir -p "$ios_products"
      cp -R "$cache/zip.app" "$ios_products/"
      bundle_ios
      echo "네이티브 빌드를 다시 쓰고 JS만 새로 넣었다($key)"
    else
      npx expo prebuild --platform ios --clean
      xcodebuild \
        -workspace ios/zip.xcworkspace \
        -scheme zip \
        -configuration Release \
        -sdk iphonesimulator \
        -destination 'generic/platform=iOS Simulator' \
        -derivedDataPath ios/build \
        CODE_SIGNING_ALLOWED=NO \
        -quiet
      if [ -n "$cache" ]; then
        rm -rf "$cache"
        mkdir -p "$cache"
        cp -R "$ios_products/zip.app" "$cache/"
        cp ios/Pods/hermes-engine/destroot/bin/hermesc "$cache/"
        printf '%s\n' "$key" > "$cache/key"
      fi
    fi
    echo "$ios_products/zip.app"
    ;;
  android)
    # 빌드할 CPU 구조. 비우면 네 가지(armeabi-v7a, arm64-v8a, x86, x86_64)를 모두 빌드해 오래 걸린다.
    # 에뮬레이터 하나만 쓸 때는 그 구조만 준다. 예: ANDROID_ARCHITECTURES=arm64-v8a (Apple Silicon), x86_64 (CI)
    arch_flag=""
    if [ -n "${ANDROID_ARCHITECTURES:-}" ]; then
      arch_flag="-PreactNativeArchitectures=$ANDROID_ARCHITECTURES"
    fi
    npx expo prebuild --platform android --clean
    if [ "$reuse" = true ]; then
      # Gradle의 번들 작업만 돌려 새 번들과 이미지·글꼴 리소스를 만든다. 리소스는 APK 안에서 컴파일되어 있어,
      # 보관한 것과 같을 때만 번들 파일을 바꿔 넣을 수 있다.
      (cd android && ./gradlew :app:createBundleReleaseJsAndAssets --console=plain $arch_flag)
      if [ "$(node e2e/hash-paths.js "$android_res")" = "$(cat "$cache/res-hash")" ]; then
        repack_android
        echo "네이티브 빌드를 다시 쓰고 JS만 새로 넣었다($key)"
      else
        echo "이미지나 글꼴 리소스가 보관한 빌드와 달라 전체 빌드한다"
        reuse=false
      fi
    fi
    if [ "$reuse" = false ]; then
      (cd android && ./gradlew assembleRelease --console=plain $arch_flag)
      if [ -n "$cache" ]; then
        rm -rf "$cache"
        mkdir -p "$cache"
        cp "$android_apk" "$cache/"
        node e2e/hash-paths.js "$android_res" > "$cache/res-hash"
        printf '%s\n' "$key" > "$cache/key"
      fi
    fi
    echo "$android_apk"
    ;;
  *)
    echo "ios 또는 android를 주세요" >&2
    exit 1
    ;;
esac
