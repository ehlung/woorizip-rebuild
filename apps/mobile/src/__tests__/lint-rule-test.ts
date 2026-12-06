/**
 * @jest-environment node
 */
import { execFileSync } from 'node:child_process';
import path from 'node:path';

/**
 * A-72: 화면 코드에 색상 값이나 간격 숫자를 직접 쓰면 린트에서 실패한다. 실제 설정(eslint.config.js)으로 ESLint를
 * 실행해, 화면 파일 자리에 둔 코드의 결과를 본다.
 */
const appRoot = path.resolve(__dirname, '../..');
// eslint 패키지는 bin 경로를 exports로 열지 않아, 패키지 본체(lib/api.js) 옆에서 찾는다.
const eslintBin = path.join(path.dirname(require.resolve('eslint')), '../bin/eslint.js');

type Message = { ruleId: string | null; message: string };

function lintScreen(code: string, file = 'app/__lint-fixture__.tsx'): Message[] {
  let output: string;
  try {
    output = execFileSync(process.execPath, [eslintBin, '--stdin', '--stdin-filename', file, '--format', 'json'], {
      cwd: appRoot,
      input: code,
      encoding: 'utf8',
    });
  } catch (error) {
    // 오류가 있으면 ESLint는 1로 끝나지만 결과는 표준 출력에 그대로 있다.
    output = (error as { stdout: string }).stdout;
  }
  return JSON.parse(output)[0].messages;
}

const restricted = (messages: Message[]) => messages.filter((m) => m.ruleId === 'no-restricted-syntax');

describe('린트 규칙', () => {
  test('A-72 화면 코드에 색상 값과 간격 숫자를 직접 쓰면 실패한다', () => {
    const messages = lintScreen(`
import { Text, View } from 'react-native';
import Ionicons from '@expo/vector-icons/Ionicons';
export default function Fixture() {
  return (
    <View style={{ padding: 12, backgroundColor: '#FFC83A' }}>
      <Text style={{ fontSize: 15, color: 'rgba(0, 0, 0, 0.5)' }}>질문</Text>
      <Ionicons name="home" size={24} />
    </View>
  );
}
`);
    expect(restricted(messages)).toHaveLength(5);
  });

  test('토큰을 쓰면 통과한다', () => {
    const messages = lintScreen(`
import { Text, View } from 'react-native';
import { useTheme } from '../src/theme/ScreenSizeProvider';
export default function Fixture() {
  const theme = useTheme();
  return (
    <View style={{ padding: theme.size.space.page, flex: 1, margin: 0, width: '100%' }}>
      <Text style={{ fontSize: theme.size.font.body, color: theme.color.text.primary }}>질문</Text>
    </View>
  );
}
`);
    expect(restricted(messages)).toEqual([]);
  });

  test('컴포넌트 폴더에도 같은 규칙이 걸린다', () => {
    const messages = lintScreen(
      `
import { View } from 'react-native';
export function Fixture() {
  return <View style={{ borderRadius: 16 }} />;
}
`,
      'src/components/__lint-fixture__.tsx',
    );
    expect(restricted(messages)).toHaveLength(1);
  });
});
