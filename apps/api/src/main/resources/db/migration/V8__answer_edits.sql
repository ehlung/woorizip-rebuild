-- 작성자가 직접 고친 제목과 요약 (0단계)
-- 설계: docs/plans/answers.md "PR 2: 답변 보기와 고치기"

-- 고친 시각이 있으면 분석 결과로 덮어쓰지 않는다(03-architecture 5장). 다시 찍으면 비운다(2026-12-03 사용자 결정).
ALTER TABLE answers ADD COLUMN title_edited_at TIMESTAMPTZ;
ALTER TABLE answers ADD COLUMN summary_edited_at TIMESTAMPTZ;
