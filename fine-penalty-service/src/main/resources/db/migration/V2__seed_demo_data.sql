-- Pandora Library - Fine & Penalty Service (S4) Demo Seed Data
-- Matches BACKEND_ALIGNMENT.md Section 9.2:
--   patron_id = 5 (reader4, card_number = PDR-2026-0004, LOCKED / OVERDUE_FINE)
--   loan_id = 4 (book_id = 3, Designing Data-Intensive Applications, BC-0005, 9 days overdue = 45,000 VND)

INSERT INTO fines (
    id,
    loan_id,
    patron_id,
    card_number,
    patron_name,
    patron_email,
    book_title,
    copy_barcode,
    due_date,
    returned_date,
    days_late,
    daily_rate,
    amount,
    status,
    last_calculated_at,
    created_at,
    updated_at,
    version
) VALUES (
    1,
    4,
    5,
    'PDR-2026-0004',
    'Reader 4',
    'reader4@pandora.lib',
    'Designing Data-Intensive Applications',
    'BC-0005',
    CURRENT_DATE - 9,
    NULL,
    9,
    5000,
    45000,
    'UNPAID',
    NOW(),
    NOW(),
    NOW(),
    0
) ON CONFLICT (loan_id) DO NOTHING;

-- Mandatory sequence reset after explicit ID insert
SELECT setval(pg_get_serial_sequence('fines', 'id'), COALESCE((SELECT MAX(id) FROM fines), 1));
