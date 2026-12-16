CREATE TABLE notifications (
    id                BIGSERIAL    PRIMARY KEY,
    patron_id         BIGINT       NOT NULL,
    recipient_email   VARCHAR(255),
    type              VARCHAR(50)  NOT NULL,
    channel           VARCHAR(20)  NOT NULL,
    title             VARCHAR(255) NOT NULL,
    content           TEXT         NOT NULL,
    reference_loan_id BIGINT,
    dedup_key         VARCHAR(255) UNIQUE,
    status            VARCHAR(20)  NOT NULL,
    is_read           BOOLEAN      NOT NULL DEFAULT FALSE,
    error_message     TEXT,
    sent_at           TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notifications_patron_created
    ON notifications (patron_id, created_at DESC);

CREATE INDEX idx_notifications_patron_channel_unread
    ON notifications (patron_id, channel, is_read);

CREATE INDEX idx_notifications_status_created
    ON notifications (status, created_at DESC);

CREATE TABLE job_execution_logs (
    id             BIGSERIAL    PRIMARY KEY,
    job_name       VARCHAR(100) NOT NULL,
    trigger_type   VARCHAR(20)  NOT NULL,
    scanned_count  INTEGER      NOT NULL DEFAULT 0,
    affected_count INTEGER      NOT NULL DEFAULT 0,
    duration_ms    BIGINT       NOT NULL DEFAULT 0,
    status         VARCHAR(30)  NOT NULL,
    message        TEXT,
    executed_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_job_execution_logs_executed_at
    ON job_execution_logs (executed_at DESC);
