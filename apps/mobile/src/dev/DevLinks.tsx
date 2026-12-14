import { useRouter } from 'expo-router';
import { Button } from '../components';

/**
 * 개발용 화면으로 가는 단추. 개발 빌드에서만 보이고 출시용 빌드(E2E)에는 없다. 서버 없이도 열 수 있게 시작 화면과 임시
 * 홈에 둔다(docs/plans/app.md PR 3-1).
 */
export function DevLinks() {
  const router = useRouter();
  if (!__DEV__) {
    return null;
  }
  return (
    <>
      <Button label="컴포넌트 미리보기" variant="secondary" onPress={() => router.push('/dev/components')} />
      <Button label="녹화 형식 확인" variant="secondary" onPress={() => router.push('/dev/recording')} />
    </>
  );
}
