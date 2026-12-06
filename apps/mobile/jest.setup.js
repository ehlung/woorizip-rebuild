// 테스트에서는 기기 저장소 대신 메모리에 저장하는 모의 구현을 쓴다(@react-native-async-storage/async-storage 제공).
jest.mock('@react-native-async-storage/async-storage', () =>
  require('@react-native-async-storage/async-storage/jest/async-storage-mock'),
);
