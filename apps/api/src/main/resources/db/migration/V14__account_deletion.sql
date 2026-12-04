-- 회원 탈퇴 (docs/plans/account-deletion.md)
-- 탈퇴하면 업로드 파일(uploads/{familyId}/{sessionId}.mp4)도 수명 주기 규칙을 기다리지 않고 삭제 작업으로 지운다.
-- 삭제 작업이 지울 수 있는 경로 모양에 업로드 파일 키 하나를 더한다.

ALTER TABLE storage_deletions DROP CONSTRAINT storage_deletions_prefix_check;
ALTER TABLE storage_deletions ADD CONSTRAINT storage_deletions_prefix_check CHECK (
    prefix ~ '^families/[0-9]+/videos/[0-9a-f-]{36}/$'
    OR prefix ~ '^videos/[0-9]+/[0-9a-f-]{36}\.mp4$'
    OR prefix ~ '^uploads/[0-9]+/[0-9a-f-]{36}\.mp4$');
