-- 틀린 초대 코드 입력 (0단계)
-- 설계: docs/plans/family.md "PR 2 설계"

-- 같은 사용자가 틀린 초대 코드를 넣은 기록. 1시간 안의 행 수로 입력을 제한한다(1시간에 10번).
-- 1시간이 지난 행은 새로 쌓을 때 지운다.
CREATE TABLE invite_code_failures (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX invite_code_failures_by_user ON invite_code_failures (user_id, created_at);
