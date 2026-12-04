-- 호칭을 없애고 이름을 별명으로 바꾼다 (0단계)
-- 결정: docs/plans/family.md "정한 것" 2026-12-04

-- 가입 때 받은 별명. 가족에 들어갈 때 그 가족에서 쓸 별명의 처음 값이 된다.
ALTER TABLE users RENAME COLUMN name TO nickname;

-- 가족 안에서 보이는 별명. 호칭(엄마, 아빠 등)은 없앤다.
ALTER TABLE members RENAME COLUMN name TO nickname;
ALTER TABLE members DROP COLUMN relation;

-- 같은 가족의 활성 구성원끼리는 별명이 겹치지 않는다. 들어올 때 겹치면 다른 별명을 받는다.
CREATE UNIQUE INDEX members_unique_nickname_per_family ON members (family_id, nickname) WHERE status = 'ACTIVE';
