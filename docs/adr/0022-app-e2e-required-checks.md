# 0022. 앱 화면 E2E의 필수 검사와 iOS 실행 시점

- 상태: 채택
- 날짜: 2026-12-11
- 관련 문제: 없음
- 바꾸는 결정: [ADR 0021](0021-app-e2e-in-ci.md)의 결정 중 "필수 검사가 아니므로 병합할 때 E2E를 기다리지 않는다", "몇 번 돌려 안정적인 것을 확인하면 필수 검사로 올린다"와 iOS E2E를 PR마다 돌리는 것

## 맥락

[ADR 0021](0021-app-e2e-in-ci.md)은 앱이 바뀐 PR마다 iOS와 Android에서 E2E를 돌리되 필수 검사로 두지 않았다. 병합할 때 E2E를 기다리지 않고 실패하면 다음 PR에서 고치며, 몇 번 돌려 안정적이면 필수 검사로 올리기로 했다. 올릴지는 PR 3-1을 병합하기 전에 정하기로 했다.

PR 2-1(#42)의 CI를 기다리면서 이 방식을 다시 봤다.

- 필수가 아닌 검사는 병합을 막지 않는다. 결과를 보고 고치는 일이 사람이 기억해서 지키는 규칙에 달려 있어, 결과가 나오기 전이나 실패한 채로 병합할 수 있다. 병합한 뒤 main에서 실패를 알면 그사이 병합한 다른 변경과 섞인다. 사용자는 병합 흐름이 누가 지켜보지 않아도 설명되어야 한다고 했다.
- GitHub은 필수 검사가 `successful`, `skipped`, `neutral` 중 하나여야 병합을 허용한다(GitHub 문서 "About protected branches"). 건너뛴 작업은 "Success"로 보고되어 필수 검사여도 병합을 막지 않는다(GitHub 문서 "Using conditions to control job execution"). `needs`로 이어진 작업은 앞 작업이 실패하면 함께 건너뛰어진다(GitHub 문서 "Workflow syntax for GitHub Actions"). 그래서 E2E 작업만 필수로 두면, 앞의 변경 확인 작업(`e2e-changes`)이 실패했을 때 E2E가 건너뛰어진 채로 병합된다.
- 느린 테스트를 파이프라인 어디에 둘지에 대해, Martin Fowler의 "Continuous Integration"은 커밋마다 도는 빌드를 10분 안에 끝내고 느린 테스트는 뒤 단계로 보내는 방식을 설명한다. "The Practical Test Pyramid"는 E2E가 흔들리기 쉬우니 꼭 필요한 만큼만 두라고 한다.
- PR에서 도는 workflow는 PR 브랜치를 main에 합친 결과(`refs/pull/N/merge`)를 테스트한다(GitHub 문서 "Events that trigger workflows"의 `pull_request`). PR을 올리기 전에 로컬에서 돌린 결과는 올린 사람의 작업 폴더를 테스트한 것이고, 돌렸는지를 GitHub이 확인할 수 없다.

결정할 때까지(2026-12-09~11, #42 병합 전) 끝까지 돈 E2E 실행은 11번이다(취소된 실행은 빼고, 다시 돌린 실행은 넣음).

| | 통과 | 실패 | 통과한 실행의 작업 시간 |
| --- | --- | --- | --- |
| Android | 11 | 0 | 빌드 재사용 5분 55초~6분 20초, 전체 빌드 10분 34초~15분 10초 |
| iOS | 7 | 4 | 빌드 재사용 9분 44초(한 번), 전체 빌드 26분 58초~37분 54초 |

iOS 실패 네 번 가운데 세 번은 앱 코드와 관계없는 실행기나 시뮬레이터 문제였다.

| 실행 | 원인 |
| --- | --- |
| main f68ea0d (12-09) | macOS 실행기를 받지 못해 15분 만에 취소됐다("The job was not acquired by Runner of type hosted even after multiple attempts", "Due to capacity constraints, jobs targeting macOS arm64 runners may experience longer queue times") |
| main 9387b8f (12-09) | Maestro가 시뮬레이터에 붙지 못했다("iOS driver not ready in time") |
| PR #42 7520630 (12-10) | 빌드 중 Expo 모듈 스캔이 5초 제한을 넘었다. 이 PR이 시뮬레이터를 빌드와 동시에 켜도록 바꾼 탓으로 보고 되돌렸다([plans/app.md](../plans/app.md)의 "PR 2-1 CI 확인") |
| PR #42 62bdf5b (12-11) | 앱을 켜는 단계에서 XCTest가 화면 조회 시간을 넘기고 시뮬레이터와 연결이 끊겼다("Timed out while evaluating UI query", "DeviceUnreachableException: Device became unreachable during deviceInfo"). 통과한 직전 실행과 비교해 문서만 바뀌었다 |

## 판단 기준

1. 병합을 막는 규칙은 GitHub이 지킨다. 사람이 결과를 확인하는 습관에 기대지 않는다.
2. 화면 흐름이 망가진 변경은 병합하기 전에 안다.
3. 앱과 관계없는 흔들림 때문에 병합이 자주 막히지 않는다.
4. PR이 기다리는 시간이 짧다.

## 후보

### A. 두 플랫폼 모두 PR마다 돌리고 필수 검사로 두지 않는다 (0021)

- 장점: 병합이 E2E를 기다리지 않는다(기준 3, 4).
- 단점: 실패해도 병합된다. 결과를 보는 일은 사람이 기억해서 해야 한다(기준 1, 2).

### B. 두 플랫폼 모두 PR의 필수 검사로 둔다 (0021의 C)

- 장점: 두 플랫폼에서 망가진 변경을 모두 병합 전에 막는다(기준 1, 2).
- 단점: iOS는 11번 중 4번 실패했고, 그중 셋은 앱과 관계없었다. 그때마다 병합이 막히고 다시 돌려야 한다(기준 3). PR이 기다리는 시간을 iOS가 정한다. 빌드를 재사용해도 10분 안팎이고, 네이티브 코드가 바뀐 PR은 30분 안팎이다(기준 4).

### C. Android E2E만 PR의 필수 검사로 두고, iOS E2E는 main 병합 뒤와 수동 실행에서 돌려 테스트 배포할 커밋을 가린다

- 장점: 병합 전 흐름 확인을 GitHub이 지킨다(기준 1, 2). Android는 11번 모두 통과했다(기준 3). 빌드를 재사용하면 6분 안팎이다(기준 4). 화면은 두 플랫폼이 같은 TypeScript 코드를 쓰므로, 흐름이 망가지면 Android에서 잡힌다(판단. 2026-12-10에 서버가 필요한 흐름을 Android에서만 돌리기로 할 때와 같은 판단).
- 단점: iOS에서만 깨지는 변경은 병합한 뒤에 안다. 테스트 배포 workflow가 생기기 전에는 iOS 결과가 막는 것이 없다.

### D. CI에서 E2E를 빼고 PR을 올리기 전에 로컬에서 돌린다

- 장점: CI 시간이 들지 않는다.
- 단점: 돌렸는지, 어느 코드로 돌렸는지 GitHub이 확인할 수 없다(기준 1). main에 합친 결과가 아니라 작업 폴더를 테스트한다.

## 결정

**C를 채택한다.** 사용자가 2026-12-11에 정했다.

- `e2e-changes`와 `e2e-android`를 main의 필수 검사(저장소 ruleset "main 필수 검사")에 넣는다. `e2e-changes`도 넣는 것은 위 `needs` 동작 때문이다. api, mobile workflow에서 `api-changes`, `mobile-changes`를 필수로 둔 것과 같은 이유다.
- 앱이 실제로 실행하는 코드가 바뀌지 않은 PR은 `e2e-android`를 건너뛰어 병합을 막지 않는다. 경로 조건은 0021 그대로다([0023](0023-e2e-on-server-changes.md)에서 바뀜).
- `e2e-ios`는 main에 병합된 커밋(push)과 수동 실행(workflow_dispatch)에서만 돈다. PR에서는 건너뛴다.
- main에 연달아 병합하면 앞 커밋의 실행은 취소되고(workflow의 `concurrency` 설정) 마지막 커밋에만 결과가 남는다.
- 앱을 테스트 배포하는 workflow를 만들 때, 배포할 커밋의 `e2e-ios`가 통과해야 배포되게 한다. 지금은 그 workflow가 없어 iOS 결과가 막는 것이 없고, 실패는 main 커밋의 검사 결과로 남는다.
- main push에서도 Android를 돌린다. PR에서 저장한 빌드 캐시는 그 PR에서만 복원되므로, PR이 복원할 main의 캐시는 main 실행이 만든다(GitHub 문서 "Dependency caching").
- iOS에서만 다르게 동작하는 것(키보드, 코드 자동 채우기)은 지금처럼 화면 PR마다 시뮬레이터로 직접 본다(2026-12-10 결정, [plans/app.md](../plans/app.md)).
- A는 기준 1, 2를, B는 기준 3, 4를, D는 기준 1을 만족하지 못한다.

## 결과

- 얻는 것: 앱 PR은 Android E2E가 통과해야 병합되고, 이 규칙은 GitHub이 지킨다. PR이 기다리는 시간은 빌드를 재사용하면 6분 안팎이다. iOS 실행기와 시뮬레이터의 흔들림이 병합을 막지 않는다. 자동 병합(`gh pr merge --auto`)이 E2E까지 기다린다.
- 잃는 것: iOS에서만 깨지는 변경은 병합한 뒤 main 실행에서 안다. 그사이 다른 PR이 병합될 수 있다. Android E2E가 앱과 관계없이 흔들리면 병합이 막힌다(지금까지 11번 중 0번).
- 후속 작업:
  - 테스트 배포 workflow를 만들 때 배포할 커밋의 `e2e-ios` 통과를 조건으로 넣는다. 앱과 관계없는 커밋은 `e2e-ios`를 건너뛰므로, 그런 커밋을 배포할 때 무엇을 볼지도 그때 정한다. 시점: STATUS 로드맵 1단계의 지인 대상 테스트 배포를 준비하는 PR.
  - Android E2E가 앱과 관계없이 실패해 병합이 막히면, 그 실행을 [plans/app.md](../plans/app.md)에 적고 이 결정을 다시 본다.

## 검증

assertion:

- 앱 화면 흐름을 망가뜨리는 변경을 올리면 그 PR의 E2E 필수 검사(`e2e-android`)가 실패해 병합할 수 없다(A-92).
- 앱은 그 커밋의 iOS E2E(`e2e-ios`)가 통과했을 때만 테스트 배포된다(A-93).
