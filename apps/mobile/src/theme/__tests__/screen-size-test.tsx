import AsyncStorage from '@react-native-async-storage/async-storage';
import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { sizeTokens } from '@woorizip/design-tokens';
import { StyleSheet } from 'react-native';
import { AppText, Button } from '../../components';
import { renderWithTheme } from '../../test-utils';
import { SCREEN_SIZE_STORAGE_KEY, useTheme } from '../ScreenSizeProvider';

function Harness() {
  const theme = useTheme();
  return (
    <>
      <AppText testID="body">이번 주 질문</AppText>
      <Button testID="primary" label="답변하기" onPress={() => {}} />
      <Button label="크게" variant="secondary" onPress={() => theme.setStep('large')} />
    </>
  );
}

const fontSizeOf = (testID: string) => StyleSheet.flatten(screen.getByTestId(testID).props.style).fontSize;

describe('화면 크기 단계', () => {
  beforeEach(async () => {
    await AsyncStorage.clear();
  });

  test('A-75 단계를 바꾸면 다시 시작하지 않아도 글자와 단추 크기가 함께 바뀐다', async () => {
    await renderWithTheme(<Harness />, 'medium');
    expect(fontSizeOf('body')).toBe(sizeTokens.medium.font.body);
    expect(StyleSheet.flatten(screen.getByTestId('primary').props.style).minHeight).toBe(sizeTokens.medium.control.button);

    await fireEvent.press(screen.getByText('크게'));

    expect(fontSizeOf('body')).toBe(sizeTokens.large.font.body);
    expect(StyleSheet.flatten(screen.getByTestId('primary').props.style).minHeight).toBe(sizeTokens.large.control.button);
  });

  test('고른 단계는 기기에 저장되고, 다음에 앱을 열면 그 단계로 시작한다', async () => {
    const first = await renderWithTheme(<Harness />);
    await fireEvent.press(screen.getByText('크게'));
    await waitFor(async () => expect(await AsyncStorage.getItem(SCREEN_SIZE_STORAGE_KEY)).toBe('large'));
    await first.unmount();

    await renderWithTheme(<Harness />);
    await waitFor(() => expect(fontSizeOf('body')).toBe(sizeTokens.large.font.body));
  });

  test('저장된 단계가 없으면 보통으로 시작하고, 알 수 없는 값은 무시한다', async () => {
    await AsyncStorage.setItem(SCREEN_SIZE_STORAGE_KEY, 'huge');
    await renderWithTheme(<Harness />);
    await act(async () => {});
    expect(fontSizeOf('body')).toBe(sizeTokens.medium.font.body);
  });

  test('글자는 기기 글자 크기 배율을 상한까지만 곱한다', async () => {
    await renderWithTheme(<Harness />, 'large');
    expect(screen.getByTestId('body').props.maxFontSizeMultiplier).toBe(1.3);
  });

  test('iOS에서 한글은 단어 단위로 줄을 바꾼다', async () => {
    await renderWithTheme(<Harness />, 'large');
    expect(screen.getByTestId('body').props.lineBreakStrategyIOS).toBe('hangul-word');
  });
});
