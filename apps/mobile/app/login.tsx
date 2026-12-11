import { useMutation } from '@tanstack/react-query';
import { login, ok } from '@woorizip/api-client';
import { checkLoginInput, describeError, type LoginInputErrors } from '@woorizip/core';
import { useCanGoBack, useRouter } from 'expo-router';
import { useEffect, useRef, useState } from 'react';
import { AccessibilityInfo, type TextInputInstance } from 'react-native';
import { AppText, Button, Header, Screen, TextField } from '../src/components';
import { loadRememberedEmail } from '../src/data/remembered-email';
import { useSession } from '../src/data/session';

type Credentials = { email: string; password: string };

/**
 * 로그인 화면(user-flows 화면 A-02). 이메일과 비밀번호로 로그인한다. 이 기기에서 로그인한 적이 있으면 그 이메일을 미리
 * 채운다(docs/plans/auth.md 남은 일). 로그인하면 세션이 계정의 화면 크기를 적용하고, 로그인 상태가 되면 RootNavigator가
 * 홈으로 옮긴다. 이메일 가입과 비밀번호 찾기 단추는 그 화면과 함께 PR 3-2, 3-3에서 이 단추 아래에 넣는다
 * (docs/plans/app.md PR 3-1).
 */
export default function LoginScreen() {
  const router = useRouter();
  const canGoBack = useCanGoBack();
  const session = useSession();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [inputErrors, setInputErrors] = useState<LoginInputErrors>({});
  const passwordField = useRef<TextInputInstance>(null);
  const emailEdited = useRef(false);
  // 요청 중에 다시 보내지 않는다. 단추는 막히지만 비밀번호 칸의 키보드 이동 키는 막히지 않고, 화면이 다시 그려지기 전에
  // 두 번 눌릴 수도 있어 isPending 대신 ref로 막는다.
  const sending = useRef(false);

  useEffect(() => {
    let active = true;
    void loadRememberedEmail().then((saved) => {
      // 불러오는 사이에 사용자가 이미 적기 시작했으면 덮어쓰지 않는다.
      if (active && saved !== null && !emailEdited.current) {
        setEmail(saved);
      }
    });
    return () => {
      active = false;
    };
  }, []);

  const signIn = useMutation({
    mutationFn: async ({ email: address, password: secret }: Credentials) => {
      const tokens = await ok(login({ email: address, password: secret }));
      await session.signIn(tokens, address);
    },
    // 기본값(online)은 기기가 오프라인이면 요청을 보내지 않고 연결될 때까지 멈춰 둔다. 그러면 단추가 오류 없이 계속 돌고,
    // 연결되면 멈춘 로그인이 저절로 나간다. 오프라인이어도 바로 보내 실패시키고 연결 안내를 보여 준다
    // (TanStack Query 문서 "Network Mode", docs/plans/app.md PR 3-1).
    networkMode: 'always',
    onError: (error) => {
      // 화면 읽기 프로그램에 오류 문구를 읽어 달라고 요청한다. Toast와 같은 방식이다.
      AccessibilityInfo.announceForAccessibility(describeError(error).message);
    },
    onSettled: () => {
      sending.current = false;
    },
  });

  const submit = () => {
    if (sending.current) {
      return;
    }
    const errors = checkLoginInput(email, password);
    setInputErrors(errors);
    if (errors.email !== undefined || errors.password !== undefined) {
      return;
    }
    sending.current = true;
    signIn.mutate({ email: email.trim(), password });
  };

  return (
    <Screen scroll>
      <Header title="로그인" onBack={canGoBack ? () => router.back() : undefined} />
      <TextField
        label="이메일"
        testID="login-email"
        value={email}
        onChangeText={(next) => {
          emailEdited.current = true;
          setEmail(next);
        }}
        error={inputErrors.email}
        keyboardType="email-address"
        autoCapitalize="none"
        autoCorrect={false}
        autoComplete="email"
        textContentType="username"
        returnKeyType="next"
        submitBehavior="submit"
        onSubmitEditing={() => passwordField.current?.focus()}
      />
      <TextField
        ref={passwordField}
        label="비밀번호"
        testID="login-password"
        value={password}
        onChangeText={setPassword}
        error={inputErrors.password}
        secureTextEntry
        autoCapitalize="none"
        autoCorrect={false}
        autoComplete="current-password"
        textContentType="password"
        returnKeyType="go"
        onSubmitEditing={submit}
      />
      {signIn.isError && (
        <AppText
          tone="accent"
          weight="semibold"
          accessibilityRole="alert"
          accessibilityLiveRegion="polite"
          testID="login-error"
        >
          {describeError(signIn.error).message}
        </AppText>
      )}
      <Button label="로그인" testID="login-submit" loading={signIn.isPending} onPress={submit} />
    </Screen>
  );
}
