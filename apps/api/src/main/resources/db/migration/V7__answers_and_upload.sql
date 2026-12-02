-- 영상 답변 업로드, 답변, 분석 작업 (0단계)
-- 설계: docs/plans/answers.md "PR 1: 업로드", 도메인: docs/03-architecture.md 3~5장

-- 구성원이 질문에 남긴 영상 답변. 한 사람은 한 질문에 답변 하나이고, 다시 찍으면 영상을 바꾼다(ADR 0004).
-- 제목, 요약, 썸네일은 분석이 끝나기 전이나 실패하면 비어 있고, 앱은 기본값(질문 문구, 기본 이미지)을 보여 준다.
CREATE TABLE answers (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    family_id          BIGINT        NOT NULL REFERENCES families (id),
    family_question_id BIGINT        NOT NULL REFERENCES family_questions (id),
    member_id          BIGINT        NOT NULL REFERENCES members (id),
    video_key          VARCHAR(200)  NOT NULL,
    analysis_status    VARCHAR(20)   NOT NULL CHECK (analysis_status IN ('ANALYZING', 'READY', 'ANALYSIS_FAILED')),
    title              VARCHAR(100),
    summary            VARCHAR(2000),
    thumbnail_key      VARCHAR(200),
    -- 지금 분석 대상인 작업. 작업 표를 만든 뒤 외래 키를 건다.
    current_job_id     BIGINT,
    created_at         TIMESTAMPTZ   NOT NULL,
    updated_at         TIMESTAMPTZ   NOT NULL,
    UNIQUE (member_id, family_question_id)
);

-- 질문(주차)별 가족 답변 목록.
CREATE INDEX answers_by_question ON answers (family_question_id);

-- 답변의 영상 하나에 대한 분석 작업 (03-architecture 5장). 다시 찍으면 새 작업이 생긴다.
-- model_versions, prompt_version, last_error_kind, last_error는 분석 결과를 받는 PR 4에서 채운다.
CREATE TABLE analysis_jobs (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    answer_id       BIGINT        NOT NULL REFERENCES answers (id),
    family_id       BIGINT        NOT NULL REFERENCES families (id),
    video_key       VARCHAR(200)  NOT NULL,
    status          VARCHAR(20)   NOT NULL CHECK (status IN ('PENDING', 'RUNNING', 'SUCCEEDED', 'FAILED', 'CANCELLED')),
    -- 워커에 넘길 때마다 1씩 올린다. 늦게 온 결과를 거르는 fencing token이다(ADR 0004).
    attempt         INTEGER       NOT NULL CHECK (attempt >= 0),
    lease_until     TIMESTAMPTZ,
    run_after       TIMESTAMPTZ   NOT NULL,
    last_error_kind VARCHAR(20)   CHECK (last_error_kind IN ('TRANSIENT', 'PERMANENT')),
    last_error      VARCHAR(1000),
    model_versions  JSONB,
    prompt_version  VARCHAR(50),
    created_at      TIMESTAMPTZ   NOT NULL,
    updated_at      TIMESTAMPTZ   NOT NULL
);

-- 한 답변에서 기다리거나 처리 중인 작업은 하나뿐이다. 다시 찍으면 이전 작업을 취소한 뒤 새 작업을 만든다(A-20).
CREATE UNIQUE INDEX analysis_jobs_one_active_per_answer ON analysis_jobs (answer_id)
    WHERE status IN ('PENDING', 'RUNNING');

-- 워커에 넘길 작업 찾기(PENDING, run_after 순)와 lease가 지난 작업 찾기(RUNNING).
CREATE INDEX analysis_jobs_pending ON analysis_jobs (run_after) WHERE status = 'PENDING';
CREATE INDEX analysis_jobs_running ON analysis_jobs (lease_until) WHERE status = 'RUNNING';

ALTER TABLE answers ADD FOREIGN KEY (current_job_id) REFERENCES analysis_jobs (id);

-- 영상 업로드 한 건 (ADR 0003). 업로드 주소는 15분 뒤 만료되고, 완료 알림은 발급 후 1일까지 받는다.
-- 앱은 upload_key에 올리고, 완료를 확인하면 서버가 videos/ 아래로 복사해 답변에 붙인다.
CREATE TABLE upload_sessions (
    id                 UUID          PRIMARY KEY,
    family_id          BIGINT        NOT NULL REFERENCES families (id),
    member_id          BIGINT        NOT NULL REFERENCES members (id),
    family_question_id BIGINT        NOT NULL REFERENCES family_questions (id),
    -- 발급할 때 그 질문에 내 답변이 있었는지. 다시 찍기 하루 20회는 이 값이 참인 세션을 센다(ADR 0004).
    retake             BOOLEAN       NOT NULL,
    upload_key         VARCHAR(200)  NOT NULL UNIQUE,
    created_at         TIMESTAMPTZ   NOT NULL,
    upload_expires_at  TIMESTAMPTZ   NOT NULL,
    completed_at       TIMESTAMPTZ,
    answer_id          BIGINT        REFERENCES answers (id),
    CHECK ((completed_at IS NULL) = (answer_id IS NULL))
);

-- 오늘(한국 시간 0시부터) 다시 찍기 세션 수 세기.
CREATE INDEX upload_sessions_retakes ON upload_sessions (member_id, family_question_id, created_at) WHERE retake;
