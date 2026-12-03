-- S3 파일 삭제 작업 (0단계)
-- 설계: docs/plans/answers.md "PR 2-2: 답변 삭제와 저장소 정리", docs/03-architecture.md 9장

-- DB와 S3는 한 트랜잭션으로 묶을 수 없어, 지울 경로를 작업으로 남기고 스케줄러가 재시도하며 지운다.
-- 경로는 영상 하나의 폴더(families/{familyId}/videos/{sessionId}/)이거나, V9 전에 만든 로컬 답변의 영상 키 하나다.
-- 빈 경로나 다른 모양의 경로로 버킷 전체를 지우는 일이 없도록 모양을 제약으로 건다.
CREATE TABLE storage_deletions (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    prefix      VARCHAR(300)  NOT NULL CHECK (
        prefix ~ '^families/[0-9]+/videos/[0-9a-f-]{36}/$' OR prefix ~ '^videos/[0-9]+/[0-9a-f-]{36}\.mp4$'),
    run_after   TIMESTAMPTZ   NOT NULL,
    attempts    INTEGER       NOT NULL CHECK (attempts >= 0),
    last_error  VARCHAR(1000),
    created_at  TIMESTAMPTZ   NOT NULL
);

-- 스케줄러가 시각이 된 작업을 찾는다.
CREATE INDEX storage_deletions_due ON storage_deletions (run_after);
