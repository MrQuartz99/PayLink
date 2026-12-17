-- Owner: Member D (notifications module, Flyway range V60-V79)
-- Transactional outbox for durable asynchronous event hand-off and per-channel delivery tracking
-- with bounded retries (FR-22, FR-23, NFR-3).

CREATE TABLE notifications.notification_outbox (
    id            UUID         PRIMARY KEY,
    event_id      UUID         NOT NULL UNIQUE,
    event_type    VARCHAR(40)  NOT NULL,
    reference     VARCHAR(80),
    correlation_id VARCHAR(80) NOT NULL,
    payload       TEXT         NOT NULL,
    status        VARCHAR(12)  NOT NULL CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED')),
    attempt_count INT          NOT NULL DEFAULT 0,
    last_error    TEXT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at  TIMESTAMPTZ,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_notification_outbox_pending
    ON notifications.notification_outbox (status, created_at ASC);
CREATE INDEX idx_notification_outbox_reference_event
    ON notifications.notification_outbox (reference, event_type);

CREATE TABLE notifications.notification_delivery (
    id             UUID         PRIMARY KEY,
    event_id       UUID         NOT NULL,
    event_type     VARCHAR(40)  NOT NULL,
    correlation_id VARCHAR(80)  NOT NULL,
    customer_id    UUID         NOT NULL,
    recipient      VARCHAR(120) NOT NULL,
    channel        VARCHAR(10)  NOT NULL CHECK (channel IN ('SMS', 'PUSH')),
    template_code  VARCHAR(40)  NOT NULL,
    body           TEXT         NOT NULL,
    status         VARCHAR(15)  NOT NULL CHECK (status IN ('PENDING', 'RETRYING', 'DELIVERED', 'UNDELIVERED')),
    attempt_count  INT          NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    last_error     TEXT,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    sent_at        TIMESTAMPTZ,
    UNIQUE (event_id, channel),
    FOREIGN KEY (template_code, channel) REFERENCES notifications.notification_template (code, channel)
);

CREATE INDEX idx_notification_delivery_status
    ON notifications.notification_delivery (status, created_at ASC);
