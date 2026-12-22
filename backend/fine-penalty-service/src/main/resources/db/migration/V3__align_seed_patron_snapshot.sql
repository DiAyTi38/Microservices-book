-- ============================================================================
-- Pandora Library - Fine & Penalty Service (S4: pandora_fine_db)
-- V3: Align seeded patron_id = 5 snapshot name & email with S1, S3, and S5
-- ============================================================================

UPDATE fines
SET patron_name  = 'Pham Duc Huy',
    patron_email = 'reader4@pandora.local',
    updated_at   = NOW()
WHERE loan_id = 4
  AND patron_id = 5
  AND (patron_name = 'Reader 4' OR patron_email = 'reader4@pandora.lib');
