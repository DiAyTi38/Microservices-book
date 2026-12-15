-- Pandora Library - Fine & Penalty Service (S4) Schema
-- Database: pandora_fine_db (PostgreSQL 16)
-- All identifiers use snake_case; no cross-database foreign keys.

CREATE TABLE fines (
    id                 BIGSERIAL    PRIMARY KEY,
    loan_id            BIGINT       NOT NULL UNIQUE,
    patron_id          BIGINT       NOT NULL,
    card_number        VARCHAR(50)  NOT NULL,
    patron_name        VARCHAR(150) NOT NULL,
    patron_email       VARCHAR(150),
    book_title         VARCHAR(255) NOT NULL,
    copy_barcode       VARCHAR(50)  NOT NULL,
    due_date           DATE         NOT NULL,
    returned_date      DATE,
    days_late          INTEGER      NOT NULL CHECK (days_late >= 0),
    daily_rate         BIGINT       NOT NULL DEFAULT 5000 CHECK (daily_rate >= 0),
    amount             BIGINT       NOT NULL CHECK (amount >= 0),
    status             VARCHAR(20)  NOT NULL DEFAULT 'UNPAID',
    last_calculated_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    version            BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_fines_status CHECK (status IN ('UNPAID', 'PAID', 'WAIVED'))
);

CREATE INDEX idx_fines_patron_status ON fines (patron_id, status);
CREATE INDEX idx_fines_card_number ON fines (card_number);
CREATE INDEX idx_fines_status ON fines (status);

CREATE TABLE payment_transactions (
    id               BIGSERIAL    PRIMARY KEY,
    fine_id          BIGINT       NOT NULL REFERENCES fines (id),
    patron_id        BIGINT       NOT NULL,
    card_number      VARCHAR(50)  NOT NULL,
    amount_paid      BIGINT       NOT NULL CHECK (amount_paid >= 0),
    payment_method   VARCHAR(20)  NOT NULL,
    reference_code   VARCHAR(100) NOT NULL UNIQUE,
    cashier_username VARCHAR(100) NOT NULL,
    paid_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payment_method CHECK (payment_method IN ('CASH', 'VIETQR'))
);

CREATE INDEX idx_payment_tx_fine_id ON payment_transactions (fine_id);
CREATE INDEX idx_payment_tx_patron_id ON payment_transactions (patron_id);
CREATE INDEX idx_payment_tx_paid_at ON payment_transactions (paid_at DESC);

CREATE TABLE job_execution_logs (
    id             BIGSERIAL    PRIMARY KEY,
    job_name       VARCHAR(100) NOT NULL,
    trigger_type   VARCHAR(20)  NOT NULL,
    scanned_count  INTEGER      NOT NULL DEFAULT 0,
    affected_count INTEGER      NOT NULL DEFAULT 0,
    duration_ms    BIGINT       NOT NULL DEFAULT 0,
    status         VARCHAR(30)  NOT NULL,
    message        TEXT,
    executed_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_job_trigger_type CHECK (trigger_type IN ('SCHEDULED', 'MANUAL')),
    CONSTRAINT chk_job_status CHECK (status IN ('SUCCESS', 'PARTIAL_SUCCESS', 'FAILED'))
);

CREATE INDEX idx_job_logs_name_executed ON job_execution_logs (job_name, executed_at DESC);
