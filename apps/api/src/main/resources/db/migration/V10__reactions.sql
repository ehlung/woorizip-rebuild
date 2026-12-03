-- 답변에 대한 반응 (0단계)
-- 설계: docs/plans/answers.md "PR 3: 반응", 도메인: docs/03-architecture.md 3장

-- 구성원은 답변 하나에 종류마다 하나씩 남긴다. 내 답변에는 남기지 않는다(서버가 막는다).
-- 답변을 지우거나 다시 찍기를 마치면 그 답변의 반응을 지운다.
CREATE TABLE reactions (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    answer_id   BIGINT       NOT NULL REFERENCES answers (id),
    member_id   BIGINT       NOT NULL REFERENCES members (id),
    type        VARCHAR(20)  NOT NULL CHECK (type IN ('LOVE', 'LAUGH', 'TOUCHED', 'CLAP')),
    created_at  TIMESTAMPTZ  NOT NULL,
    UNIQUE (answer_id, member_id, type)
);
