/**
 * TanStack Query의 쿼리 키. 같은 데이터를 화면 여러 곳에서 쓰거나 무효화할 때 이 함수로만 키를 만든다(03-architecture
 * 10장). 2단계의 웹도 같은 키를 쓴다. 가족 데이터는 가족 ID 아래에 두어, 가족 단위로 한꺼번에 무효화할 수 있게 한다.
 */
export const queryKeys = {
  me: () => ['me'] as const,
  accountDeletion: () => ['me', 'account-deletion'] as const,
  family: (familyId: number) => ['families', familyId] as const,
  members: (familyId: number) => ['families', familyId, 'members'] as const,
  questions: (familyId: number) => ['families', familyId, 'questions'] as const,
  currentQuestion: (familyId: number) => ['families', familyId, 'questions', 'current'] as const,
  weekAnswers: (familyId: number, weekNumber: number) =>
    ['families', familyId, 'questions', weekNumber, 'answers'] as const,
  answer: (familyId: number, answerId: number) => ['families', familyId, 'answers', answerId] as const,
};
