-- ============================================================================
-- Pandora Library - Borrowing Service (S3: pandora_borrowing_db)
-- V4: Transactional compensation outbox for failed S2/S4 saga rollbacks (M1, M2)
-- ============================================================================

CREATE TABLE IF NOT EXISTS compensation_tasks (
    id            BIGSERIAL    PRIMARY KEY,
    task_type     VARCHAR(50)  NOT NULL,
    reference_key VARCHAR(100) NOT NULL,
    payload_json  TEXT         NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    attempts      INTEGER      NOT NULL DEFAULT 0,
    max_attempts  INTEGER      NOT NULL DEFAULT 10,
    next_retry_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    last_error    TEXT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_compensation_tasks_type
        CHECK (task_type IN ('CATALOG_COPY_ROLLBACK', 'FINE_SETTLEMENT_REVERT')),
    CONSTRAINT chk_compensation_tasks_status
        CHECK (status IN ('PENDING', 'COMPLETED', 'DEAD_LETTER'))
);

CREATE INDEX IF NOT EXISTS idx_compensation_tasks_due
    ON compensation_tasks (status, next_retry_at);

CREATE INDEX IF NOT EXISTS idx_compensation_tasks_reference
    ON compensation_tasks (reference_key);
