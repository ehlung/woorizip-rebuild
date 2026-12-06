import { type ScreenSize, screenSizes } from '@woorizip/design-tokens';
import { Redirect, useRouter } from 'expo-router';
import { type ReactNode, useState } from 'react';
import { View } from 'react-native';
import {
  AnalyzingState,
  AppText,
  Avatar,
  Button,
  Card,
  Chip,
  ConfirmDialog,
  EmptyState,
  ErrorState,
  Header,
  IconButton,
  LoadingState,
  Screen,
  TextField,
  useToast,
} from '../../src/components';
import { useTheme } from '../../src/theme/ScreenSizeProvider';

const stepLabel: Record<ScreenSize, string> = { small: '작게', medium: '보통', large: '크게' };

/**
 * 공통 컴포넌트를 지금 단계로 한눈에 보는 개발용 화면(ADR 0015 후속 작업). 단계를 바꾸면 앱을 다시 시작하지 않아도
 * 모든 컴포넌트가 함께 바뀐다. 운영 빌드에서는 열리지 않는다.
 */
export default function ComponentsPreview() {
  const router = useRouter();
  const theme = useTheme();
  const toast = useToast();
  const [dialog, setDialog] = useState(false);
  const [nickname, setNickname] = useState('');

  if (!__DEV__) {
    return <Redirect href="/" />;
  }

  return (
    <Screen scroll>
      <Header title="컴포넌트 미리보기" onBack={() => router.back()} />

      <View accessibilityRole="radiogroup" accessibilityLabel="화면 크기" style={{ flexDirection: 'row', gap: theme.size.space.inline }}>
        {screenSizes.map((step) => (
          <View key={step} style={{ flex: 1 }}>
            <Button
              label={stepLabel[step]}
              variant={theme.step === step ? 'primary' : 'secondary'}
              onPress={() => theme.setStep(step)}
            />
          </View>
        ))}
      </View>

      <Section title="글자">
        <AppText variant="display">이번 주 질문</AppText>
        <AppText variant="title">국민학교 앞 쫀드기</AppText>
        <AppText>연탄불에 구워 먹던 쫀드기 이야기. 지금도 시장에서 보이면 꼭 산대요.</AppText>
        <AppText variant="caption" tone="secondary">
          아빠 · 12월 7일
        </AppText>
      </Section>

      <Section title="단추">
        <Button label="답변하기" icon="videocam-outline" onPress={() => toast.show('답변하기를 눌렀어요')} />
        <Button label="다시 찍기" variant="secondary" onPress={() => setDialog(true)} />
        <Button label="나중에 하기" variant="ghost" onPress={() => toast.show('나중에 하기를 눌렀어요')} />
        <Button label="올리는 중" loading onPress={() => {}} />
        <Button label="오늘은 더 찍을 수 없어요" disabled onPress={() => {}} />
        <View style={{ flexDirection: 'row', gap: theme.size.space.inline }}>
          <IconButton icon="chevron-back" accessibilityLabel="뒤로" onPress={() => {}} />
          <IconButton icon="camera-reverse-outline" accessibilityLabel="카메라 전환" variant="subtle" onPress={() => {}} />
        </View>
      </Section>

      <Section title="입력칸">
        <TextField label="별명" value={nickname} onChangeText={setNickname} hint="가족 안에서 불릴 이름이에요" />
        <TextField label="이메일" value="mom@example" error="이메일 주소를 확인해 주세요" onChangeText={() => {}} />
      </Section>

      <Section title="가족 얼굴 동그라미">
        <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: theme.size.space.gap }}>
          <Avatar nickname="제주 할머니" status="answered" />
          <Avatar nickname="아빠" status="answered" />
          <Avatar nickname="엄마" status="analyzing" />
          <Avatar nickname="곰돌이" status="pending" />
        </View>
      </Section>

      <Section title="알약과 카드">
        <Chip label="12주차" />
        <Chip label="AI 정리 중" tone="accent" />
        <Card>
          <AppText weight="bold">카드 안의 제목</AppText>
          <AnalyzingState />
        </Card>
      </Section>

      <Section title="공통 상태">
        <Card>
          <LoadingState />
        </Card>
        <Card>
          <EmptyState title="아직 답변이 없어요" message="가족 중 처음으로 답변을 남겨 보세요" />
        </Card>
        <Card>
          <ErrorState onRetry={() => toast.show('다시 불러올게요')} />
        </Card>
      </Section>

      <ConfirmDialog
        visible={dialog}
        title="다시 찍을까요?"
        message="다시 찍으면 지금 영상이 바뀌어요. 가족이 남긴 반응 3개도 함께 사라져요."
        confirmLabel="다시 찍기"
        onConfirm={() => setDialog(false)}
        onCancel={() => setDialog(false)}
      />
    </Screen>
  );
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  const theme = useTheme();
  return (
    <View style={{ gap: theme.size.space.gap }}>
      <AppText variant="caption" weight="semibold" tone="secondary" accessibilityRole="header">
        {title}
      </AppText>
      {children}
    </View>
  );
}
