import { act, fireEvent, screen } from '@testing-library/react-native';
import { sizeTokens } from '@woorizip/design-tokens';
import { StyleSheet } from 'react-native';
import { renderWithTheme } from '../../test-utils';
import { Avatar } from '../Avatar';
import { Button } from '../Button';
import { ConfirmDialog } from '../ConfirmDialog';
import { IconButton } from '../IconButton';
import { ErrorState } from '../StateView';
import { TextField } from '../TextField';
import { TOAST_DURATION_MS, useToast } from '../Toast';

describe('공통 컴포넌트', () => {
  test('비활성 단추는 눌리지 않고 화면 읽기 프로그램에 비활성으로 알린다', async () => {
    const onPress = jest.fn();
    await renderWithTheme(<Button label="오늘은 더 찍을 수 없어요" disabled onPress={onPress} />);
    const button = screen.getByRole('button', { name: '오늘은 더 찍을 수 없어요' });
    await fireEvent.press(button);
    expect(onPress).not.toHaveBeenCalled();
    expect(button).toBeDisabled();
  });

  test('요청 중인 단추는 다시 눌리지 않고 바쁨 상태로 알린다', async () => {
    const onPress = jest.fn();
    await renderWithTheme(<Button label="올리는 중" loading onPress={onPress} />);
    const button = screen.getByRole('button', { name: '올리는 중' });
    await fireEvent.press(button);
    expect(onPress).not.toHaveBeenCalled();
    expect(button).toBeBusy();
  });

  test.each(['small', 'medium', 'large'] as const)('%s 단계에서 아이콘 단추는 읽을 이름이 있고 터치 영역 크기다', async (step) => {
    await renderWithTheme(<IconButton icon="chevron-back" accessibilityLabel="뒤로" onPress={() => {}} />, step);
    const style = StyleSheet.flatten(screen.getByRole('button', { name: '뒤로' }).props.style);
    expect(style.width).toBe(sizeTokens[step].control.touch);
    expect(style.height).toBe(sizeTokens[step].control.touch);
  });

  test('오류 상태는 빈 화면 대신 안내와 다시 시도 단추를 보여 준다', async () => {
    const onRetry = jest.fn();
    await renderWithTheme(<ErrorState onRetry={onRetry} />);
    expect(screen.getByText('불러오지 못했어요. 잠시 뒤에 다시 해 주세요.')).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: '다시 시도' }));
    expect(onRetry).toHaveBeenCalledTimes(1);
  });

  test('얼굴 동그라미는 색만이 아니라 말로도 상태를 알린다', async () => {
    await renderWithTheme(<Avatar nickname="곰돌이" status="pending" />);
    expect(screen.getByLabelText('곰돌이, 아직')).toBeOnTheScreen();
  });

  test('입력칸은 이름표로 찾을 수 있고, 오류가 있으면 안내를 보여 준다', async () => {
    await renderWithTheme(<TextField label="이메일" value="mom@" error="이메일 주소를 확인해 주세요" onChangeText={() => {}} />);
    expect(screen.getByLabelText('이메일')).toBeOnTheScreen();
    expect(screen.getByText('이메일 주소를 확인해 주세요')).toBeOnTheScreen();
  });

  test('확인 창은 확인과 취소를 각각 알린다', async () => {
    const onConfirm = jest.fn();
    const onCancel = jest.fn();
    await renderWithTheme(
      <ConfirmDialog
        visible
        title="다시 찍을까요?"
        message="지금 영상이 바뀌어요."
        confirmLabel="다시 찍기"
        onConfirm={onConfirm}
        onCancel={onCancel}
      />,
    );
    await fireEvent.press(screen.getByRole('button', { name: '다시 찍기' }));
    await fireEvent.press(screen.getByRole('button', { name: '취소' }));
    expect(onConfirm).toHaveBeenCalledTimes(1);
    expect(onCancel).toHaveBeenCalledTimes(1);
  });

  test('짧은 알림은 정해진 시간 동안 보였다가 사라진다', async () => {
    jest.useFakeTimers();
    function Trigger() {
      const toast = useToast();
      return <Button label="남기기" onPress={() => toast.show('반응을 남겼어요')} />;
    }
    await renderWithTheme(<Trigger />);
    await fireEvent.press(screen.getByRole('button', { name: '남기기' }));
    expect(screen.getByText('반응을 남겼어요')).toBeOnTheScreen();
    await act(async () => {
      jest.advanceTimersByTime(TOAST_DURATION_MS);
    });
    expect(screen.queryByText('반응을 남겼어요')).toBeNull();
    jest.useRealTimers();
  });
});
