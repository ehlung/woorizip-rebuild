import { requireOptionalNativeModule } from 'expo';

type VideoContainerModule = {
  remuxToMp4(uri: string): Promise<string>;
};

/** iOS에만 있는 네이티브 모듈이다. Android와 테스트 환경에서는 없다. */
const native = requireOptionalNativeModule<VideoContainerModule>('VideoContainer');

/**
 * iOS 녹화본(mov)을 다시 인코딩하지 않고 mp4로 옮겨 새 파일 주소를 돌려준다(docs/plans/app.md PR 2).
 * 모듈이 없는 플랫폼에서는 받은 주소를 그대로 돌려준다.
 */
export async function remuxToMp4(uri: string): Promise<string> {
  return native === null ? uri : native.remuxToMp4(uri);
}
