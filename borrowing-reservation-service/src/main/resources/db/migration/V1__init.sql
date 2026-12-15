-- ============================================================================
-- Pandora Library - Borrowing Service (S3: pandora_borrowing_db)
-- V1: Initial schema for loans table (Spec v1.1 - Final Locked Specification)
-- ============================================================================

CREATE TABLE loans (
    id                 BIGSERIAL    PRIMARY KEY,
    patron_id          BIGINT       NOT NULL,
    card_number        VARCHAR(32)  NOT NULL,
    patron_name        VARCHAR(150) NOT NULL,
    patron_email       VARCHAR(150) NOT NULL,
    book_id            BIGINT       NOT NULL,
    copy_barcode       VARCHAR(32)  NOT NULL,
    book_title         VARCHAR(255) NOT NULL,
    status             VARCHAR(20)  NOT NULL,
    loan_date          DATE         NOT NULL,
    due_date           DATE         NOT NULL,
    returned_at        TIMESTAMPTZ,
    renewal_count      INTEGER      NOT NULL DEFAULT 0,
    librarian_username VARCHAR(100) NOT NULL,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_loans_status CHECK (status IN ('ACTIVE', 'RETURNED', 'LOST')),
    CONSTRAINT chk_loans_renewal_count CHECK (renewal_count >= 0 AND renewal_count <= 2),
    CONSTRAINT chk_loans_due_date CHECK (due_date >= loan_date)
);

-- Guarantee at DB level that a physical copy cannot have two ACTIVE loans concurrently
CREATE UNIQUE INDEX uq_loans_active_copy_barcode
    ON loans (copy_barcode)
    WHERE status = 'ACTIVE';

-- Query optimization for patron loans, max active loan count, and S4/S5 feeds
CREATE INDEX idx_loans_patron_status_due
    ON loans (patron_id, status, due_date);

CREATE INDEX idx_loans_status_due_date
    ON loans (status, due_date);

CREATE INDEX idx_loans_card_number
    ON loans (card_number);
