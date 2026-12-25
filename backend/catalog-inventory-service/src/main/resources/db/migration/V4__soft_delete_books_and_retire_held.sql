-- ============================================================================
-- Pandora Library - Catalog & Inventory Service (S2: pandora_catalog_db)
-- V4: Soft delete for books/book_copies (M6) + retire unsupported HELD seed copies (M7)
-- ============================================================================

ALTER TABLE books
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

ALTER TABLE book_copies
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

-- Replace global ISBN uniqueness with active-only partial unique index so a soft-deleted ISBN can be re-cataloged
ALTER TABLE books
    DROP CONSTRAINT IF EXISTS books_isbn_key;

CREATE UNIQUE INDEX IF NOT EXISTS uq_books_active_isbn
    ON books (isbn)
    WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_books_deleted_at
    ON books (deleted_at)
    WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_book_copies_deleted_at
    ON book_copies (book_id, status)
    WHERE deleted_at IS NULL;

-- M7: Spec v1.1 does not support reservation holds; migrate legacy seed HELD copies to MAINTENANCE
-- so they do not stay permanently unborrowable/undeletable without a hold workflow.
UPDATE book_copies
SET status = 'MAINTENANCE',
    condition_note = CASE
        WHEN condition_note IS NULL OR condition_note = '' THEN 'Maintenance (legacy HELD retired in Spec v1.1)'
        ELSE LEFT(condition_note || ' [HELD retired]', 255)
    END,
    updated_at = NOW()
WHERE status = 'HELD'
  AND deleted_at IS NULL;
