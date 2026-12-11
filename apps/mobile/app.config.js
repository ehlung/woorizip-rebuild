// 앱 설정은 app.json에 두고, 여기서는 빌드 환경에 따라 바뀌는 것만 더한다. Expo CLI는 app.json을 먼저 읽어 이 함수에
// config로 넘긴다(Expo 문서 "Configuration": "Expo CLI will read the app.json first and send the normalized results to
// the app.config.js").
//
// E2E_ALLOW_CLEARTEXT=1: Android E2E 빌드. 에뮬레이터가 컴퓨터의 API 서버를 평문 http(http://10.0.2.2:8080)로 부르므로
// 평문 http를 허용한다. Android 9 이상은 기본으로 막는다(Expo 문서 "BuildProperties"의 usesCleartextTraffic).
// e2e/build.sh와 e2e/native-key.sh만 Android일 때 이 값을 켠다. 운영 빌드에서는 켜지 않는다(docs/plans/app.md PR 3-1).
module.exports = ({ config }) => {
  if (process.env.E2E_ALLOW_CLEARTEXT !== '1') {
    return config;
  }
  return {
    ...config,
    plugins: [...(config.plugins ?? []), ['expo-build-properties', { android: { usesCleartextTraffic: true } }]],
  };
};
