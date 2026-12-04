-- 푸시 알림의 기기와 발송 작업 (0단계)
-- 설계: docs/plans/push.md "PR 1: 기기와 발송 장치", docs/03-architecture.md 7장

-- 알림을 받을 기기. 받는 사람은 구성원이다. 한 기기(토큰)는 한 구성원에게만 등록된다.
CREATE TABLE push_devices (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id     BIGINT        NOT NULL REFERENCES members (id),
    token         VARCHAR(255)  NOT NULL UNIQUE,
    registered_at TIMESTAMPTZ   NOT NULL
);

CREATE INDEX push_devices_by_member ON push_devices (member_id);

-- 기기 하나에 보낼 알림 하나. 원인과 같은 트랜잭션에서 저장하고 스케줄러가 보낸다.
-- 같은 원인으로 같은 기기에 두 번 만들지 않는다. 기기를 지우면 함께 지운다.
CREATE TABLE push_deliveries (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    device_id           BIGINT        NOT NULL REFERENCES push_devices (id) ON DELETE CASCADE,
    cause_key           VARCHAR(120)  NOT NULL,
    title               VARCHAR(200)  NOT NULL,
    body                VARCHAR(500)  NOT NULL,
    data                JSONB         NOT NULL,
    status              VARCHAR(20)   NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    send_after          TIMESTAMPTZ   NOT NULL,
    attempts            INTEGER       NOT NULL CHECK (attempts >= 0),
    last_error          VARCHAR(1000),
    -- Expo가 받았다고 준 티켓(push ticket). 15분 뒤 이 ID로 영수증(push receipt)을 확인한다.
    ticket_id           VARCHAR(100),
    receipt_check_after TIMESTAMPTZ,
    receipt_checked_at  TIMESTAMPTZ,
    created_at          TIMESTAMPTZ   NOT NULL,
    finished_at         TIMESTAMPTZ,
    UNIQUE (cause_key, device_id)
);

CREATE INDEX push_deliveries_due ON push_deliveries (send_after) WHERE status = 'PENDING';
CREATE INDEX push_deliveries_receipts ON push_deliveries (receipt_check_after)
    WHERE status = 'SENT' AND receipt_checked_at IS NULL;
CREATE INDEX push_deliveries_finished ON push_deliveries (finished_at) WHERE status <> 'PENDING';
