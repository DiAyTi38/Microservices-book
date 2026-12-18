-- ============================================================================
-- Pandora Library - Borrowing Service (S3: pandora_borrowing_db)
-- V3: Concurrency guards for duplicate book checkout & optimistic loan locking
-- ============================================================================

CREATE UNIQUE INDEX IF NOT EXISTS uq_loans_active_patron_book
    ON loans (patron_id, book_id)
    WHERE status = 'ACTIVE';

ALTER TABLE loans
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
