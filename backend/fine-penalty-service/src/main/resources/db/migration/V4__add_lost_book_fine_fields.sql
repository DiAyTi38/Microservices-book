-- Add fine_type and replacement_fee to distinguish overdue fines from lost-book compensation fines
ALTER TABLE fines
    ADD COLUMN IF NOT EXISTS fine_type VARCHAR(20) NOT NULL DEFAULT 'OVERDUE',
    ADD COLUMN IF NOT EXISTS replacement_fee BIGINT NOT NULL DEFAULT 0;

ALTER TABLE fines
    DROP CONSTRAINT IF EXISTS chk_fines_type,
    ADD CONSTRAINT chk_fines_type CHECK (fine_type IN ('OVERDUE', 'LOST_BOOK'));

ALTER TABLE fines
    DROP CONSTRAINT IF EXISTS chk_fines_replacement_fee,
    ADD CONSTRAINT chk_fines_replacement_fee CHECK (replacement_fee >= 0);
