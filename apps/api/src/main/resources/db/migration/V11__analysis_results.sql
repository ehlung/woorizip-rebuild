-- 분석 결과 반영 (0단계)
-- 설계: docs/plans/answers.md "PR 4-2: 분석 결과 보고와 반영", 분석 단계: docs/03-architecture.md 6장

-- 받아쓰기 결과. 2단계 의미 검색과 AI 품질 평가에 쓰고, 회원 탈퇴 때 지운다(03-architecture 9장).
ALTER TABLE answers ADD COLUMN transcript TEXT;

-- 워커가 형식을 바꿔 올린 재생용 영상. 있으면 원본 대신 재생한다(03-architecture 6장의 TRANSCODE).
ALTER TABLE answers ADD COLUMN playback_key VARCHAR(200);
