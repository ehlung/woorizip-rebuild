import { CameraView, useCameraPermissions, useMicrophonePermissions, type VideoCodec, type VideoQuality } from 'expo-camera';
import { File } from 'expo-file-system';
import { Redirect, useRouter } from 'expo-router';
import * as Sharing from 'expo-sharing';
import { useEffect, useRef, useState } from 'react';
import { View } from 'react-native';
import { remuxToMp4 } from '../../modules/video-container';
import { AppText, Button, Card, Header, Screen, useToast } from '../../src/components';
import { useTheme } from '../../src/theme/ScreenSizeProvider';

/** 답변 영상의 최대 길이(ADR 0003) */
const MAX_SECONDS = 180;

/**
 * 시험할 녹화 설정(docs/plans/app.md PR 2). 코덱은 iOS에서만 고를 수 있고 `avc1`은 H.264다. `videoBitrate`는 iOS에서
 * 코덱을 함께 정해야 쓴다. 3분 100MB 미만이 되려면 소리까지 평균 약 4.4Mbps 아래여야 해서 영상은 3.5Mbps로 둔다.
 * `videoQuality`는 타입 설명에 Android 전용이라고 되어 있지만 expo-camera 58의 iOS 코드는 이 값으로 녹화 해상도를
 * 정하고, 값이 없으면 1080p로 찍는다. 그래서 720p 설정을 따로 두고 실기기에서 확인한다.
 */
const presets = {
  default: { label: '기본값', codec: undefined, videoBitrate: undefined, videoQuality: undefined },
  h264: { label: 'H.264', codec: 'avc1', videoBitrate: undefined, videoQuality: undefined },
  h264Bitrate: { label: 'H.264, 3.5Mbps', codec: 'avc1', videoBitrate: 3_500_000, videoQuality: undefined },
  h264720: { label: '720p, H.264', codec: 'avc1', videoBitrate: undefined, videoQuality: '720p' },
  h264720Bitrate: { label: '720p, H.264, 3.5Mbps', codec: 'avc1', videoBitrate: 3_500_000, videoQuality: '720p' },
} satisfies Record<
  string,
  { label: string; codec: VideoCodec | undefined; videoBitrate: number | undefined; videoQuality: VideoQuality | undefined }
>;

type PresetName = keyof typeof presets;
type Facing = 'front' | 'back';
type Remuxed = { uri: string; bytes: number; milliseconds: number };
type Recorded = {
  id: number;
  preset: PresetName;
  facing: Facing;
  seconds: number;
  uri: string;
  bytes: number;
  codec?: string;
  mp4?: Remuxed;
};

const megabytes = (bytes: number) => (bytes / 1_000_000).toFixed(1);

/**
 * 녹화 형식을 실기기에서 확인하는 개발용 화면(docs/plans/app.md PR 2, ADR 0007). 녹화한 파일의 크기와 iOS가 알려 준
 * 코덱을 보여 주고, 공유로 컴퓨터에 보내 ffprobe로 해상도, 코덱, 컨테이너를 확인한다. 운영 빌드에서는 열리지 않는다.
 */
export default function RecordingCheck() {
  const router = useRouter();
  const theme = useTheme();
  const toast = useToast();
  const camera = useRef<CameraView>(null);
  const [cameraPermission, requestCameraPermission] = useCameraPermissions();
  const [microphonePermission, requestMicrophonePermission] = useMicrophonePermissions();
  const [preset, setPreset] = useState<PresetName>('default');
  const [facing, setFacing] = useState<Facing>('front');
  const [ready, setReady] = useState(false);
  const [startedAt, setStartedAt] = useState<number | null>(null);
  const [elapsed, setElapsed] = useState(0);
  const [results, setResults] = useState<Recorded[]>([]);

  useEffect(() => {
    if (startedAt === null) {
      return;
    }
    const timer = setInterval(() => setElapsed(Math.floor((Date.now() - startedAt) / 1000)), 500);
    return () => clearInterval(timer);
  }, [startedAt]);

  if (!__DEV__) {
    return <Redirect href="/" />;
  }

  const granted = cameraPermission?.granted === true && microphonePermission?.granted === true;
  const recording = startedAt !== null;

  const record = async () => {
    if (camera.current === null) {
      return;
    }
    const begin = Date.now();
    setElapsed(0);
    setStartedAt(begin);
    try {
      const { codec } = presets[preset];
      const result = await camera.current.recordAsync({ maxDuration: MAX_SECONDS, ...(codec ? { codec } : {}) });
      if (result !== undefined) {
        // 문서는 iOS에서 쓴 코덱도 함께 돌려준다고 하지만 타입에는 없어, 있을 때만 읽는다.
        const reported = (result as { codec?: unknown }).codec;
        setResults((previous) => [
          {
            id: begin,
            preset,
            facing,
            seconds: Math.round((Date.now() - begin) / 1000),
            uri: result.uri,
            bytes: new File(result.uri).size,
            codec: typeof reported === 'string' ? reported : undefined,
          },
          ...previous,
        ]);
      }
    } catch (error) {
      toast.show(`녹화하지 못했어요: ${String(error)}`);
    } finally {
      setStartedAt(null);
    }
  };

  // 녹화본(mov)을 mp4로 옮기는 데 걸리는 시간을 잰다. 사용자가 기다림을 느끼는지 판단하는 근거로 쓴다.
  const remux = async (item: Recorded) => {
    try {
      const begin = Date.now();
      const uri = await remuxToMp4(item.uri);
      const mp4 = { uri, bytes: new File(uri).size, milliseconds: Date.now() - begin };
      setResults((previous) => previous.map((entry) => (entry.id === item.id ? { ...entry, mp4 } : entry)));
    } catch (error) {
      toast.show(`mp4로 옮기지 못했어요: ${String(error)}`);
    }
  };

  const share = async (uri: string) => {
    try {
      await Sharing.shareAsync(uri);
    } catch (error) {
      toast.show(`공유하지 못했어요: ${String(error)}`);
    }
  };

  return (
    <Screen scroll>
      <Header title="녹화 형식 확인" onBack={() => router.back()} />
      <View style={{ gap: theme.size.space.section, paddingBottom: theme.size.space.section }}>
        {!granted ? (
          <Card>
            <AppText>녹화하려면 카메라와 마이크 권한이 필요해요.</AppText>
            <Button label="카메라 권한" onPress={() => void requestCameraPermission()} />
            <Button label="마이크 권한" variant="secondary" onPress={() => void requestMicrophonePermission()} />
          </Card>
        ) : (
          <>
            <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: theme.size.space.inline }}>
              {(Object.keys(presets) as PresetName[]).map((name) => (
                <Button
                  key={name}
                  label={presets[name].label}
                  variant={name === preset ? 'primary' : 'secondary'}
                  disabled={recording}
                  onPress={() => setPreset(name)}
                />
              ))}
            </View>
            <CameraView
              ref={camera}
              mode="video"
              facing={facing}
              videoBitrate={presets[preset].videoBitrate}
              videoQuality={presets[preset].videoQuality}
              onCameraReady={() => setReady(true)}
              style={{ width: '100%', aspectRatio: 3 / 4, borderRadius: theme.radius.card, overflow: 'hidden' }}
            />
            <AppText accessibilityLiveRegion="polite">
              {recording ? `녹화 중 ${elapsed}초, 남은 시간 ${Math.max(MAX_SECONDS - elapsed, 0)}초` : '최대 3분까지 녹화해요.'}
            </AppText>
            {recording ? (
              <Button label="녹화 멈추기" icon="stop" onPress={() => camera.current?.stopRecording()} />
            ) : (
              <View style={{ gap: theme.size.space.gap }}>
                <Button label="녹화 시작" icon="videocam" disabled={!ready} onPress={() => void record()} />
                <Button
                  label={facing === 'front' ? '뒤 카메라로' : '앞 카메라로'}
                  variant="secondary"
                  onPress={() => setFacing(facing === 'front' ? 'back' : 'front')}
                />
              </View>
            )}
          </>
        )}
        {results.map((item) => (
          <Card key={item.id}>
            <AppText weight="bold">
              {presets[item.preset].label}, {item.facing === 'front' ? '앞' : '뒤'} 카메라, {item.seconds}초
            </AppText>
            <AppText tone="secondary">
              {megabytes(item.bytes)}MB, 코덱 {item.codec ?? '알 수 없음'}, {item.uri.split('.').pop()} 파일
            </AppText>
            <Button label="컴퓨터로 보내기" variant="secondary" icon="share-outline" onPress={() => void share(item.uri)} />
            {item.mp4 === undefined ? (
              <Button label="mp4로 옮기기" variant="secondary" onPress={() => void remux(item)} />
            ) : (
              <>
                <AppText tone="secondary">
                  mp4로 옮김: {megabytes(item.mp4.bytes)}MB, {(item.mp4.milliseconds / 1000).toFixed(2)}초 걸림
                </AppText>
                <Button
                  label="mp4 보내기"
                  variant="secondary"
                  icon="share-outline"
                  onPress={() => void share(item.mp4?.uri ?? item.uri)}
                />
              </>
            )}
          </Card>
        ))}
      </View>
    </Screen>
  );
}
