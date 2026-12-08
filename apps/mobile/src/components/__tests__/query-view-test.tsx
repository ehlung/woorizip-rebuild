import { useQuery } from '@tanstack/react-query';
import { ApiError, NetworkError } from '@woorizip/api-client';
import { fireEvent, screen } from '@testing-library/react-native';
import { AppText, QueryView } from '..';
import { renderWithQuery } from '../../test-utils';

function Answers({ load }: { load: () => Promise<string[]> }) {
  const query = useQuery({ queryKey: ['answers'], queryFn: load });
  return (
    <QueryView query={query} isEmpty={(answers) => answers.length === 0} empty={{ title: '첫 번째 답변을 남겨 보세요' }}>
      {(answers) => <AppText>{answers.join(', ')}</AppText>}
    </QueryView>
  );
}

describe('불러오는 화면', () => {
  test('A-77 불러오지 못하면 빈 화면 대신 오류 문구와 다시 시도 단추를 보여 주고, 누르면 다시 불러온다', async () => {
    const load = jest
      .fn<Promise<string[]>, []>()
      .mockRejectedValueOnce(new NetworkError(new TypeError('Network request failed')))
      .mockResolvedValueOnce(['국민학교 앞 쫀드기']);
    await renderWithQuery(<Answers load={load} />);

    expect(await screen.findByText('인터넷 연결을 확인하고 다시 시도해 주세요.')).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: '다시 시도' }));

    expect(await screen.findByText('국민학교 앞 쫀드기')).toBeOnTheScreen();
    expect(load).toHaveBeenCalledTimes(2);
  });

  test('서버 오류 코드가 있으면 오류 표의 문구를 보여 준다', async () => {
    const load = () => Promise.reject(new ApiError(404, { status: 404, code: 'NOT_FOUND' }));
    await renderWithQuery(<Answers load={load} />);

    expect(await screen.findByText('찾을 수 없어요. 지워졌을 수 있어요.')).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: '다시 시도' })).toBeOnTheScreen();
  });

  test('불러오는 동안에는 불러오는 중이라고 알리고, 비어 있으면 빈 상태를 보여 준다', async () => {
    let finish: (answers: string[]) => void = () => {};
    const load = () =>
      new Promise<string[]>((resolve) => {
        finish = resolve;
      });
    await renderWithQuery(<Answers load={load} />);

    expect(screen.getByText('불러오는 중이에요')).toBeOnTheScreen();
    finish([]);
    expect(await screen.findByText('첫 번째 답변을 남겨 보세요')).toBeOnTheScreen();
  });
});
