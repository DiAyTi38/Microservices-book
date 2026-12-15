-- ============================================================================
-- Pandora Library - Borrowing Service (S3: pandora_borrowing_db)
-- V2: Cross-DB aligned demo seed data (Spec v1.1 Section 9.2)
-- Note: Uses CURRENT_DATE (Asia/Ho_Chi_Minh). Reset Docker volume before demo
--       so relative dates (+2 days, -2 days, -9 days) stay exact.
-- ============================================================================

INSERT INTO loans (
    id,
    patron_id,
    card_number,
    patron_name,
    patron_email,
    book_id,
    copy_barcode,
    book_title,
    status,
    loan_date,
    due_date,
    returned_at,
    renewal_count,
    librarian_username
) VALUES
    (
        1,
        2,
        'PDR-2026-0001',
        'Nguyen Minh Anh',
        'reader1@pandora.local',
        1,
        'BC-0001',
        'Effective Java (3rd Edition)',
        'ACTIVE',
        CURRENT_DATE - 5,
        CURRENT_DATE + 9,
        NULL,
        0,
        'librarian'
    ),
    (
        2,
        3,
        'PDR-2026-0002',
        'Tran Quoc Bao',
        'reader2@pandora.local',
        2,
        'BC-0003',
        'Clean Code',
        'ACTIVE',
        CURRENT_DATE - 12,
        CURRENT_DATE + 2,
        NULL,
        0,
        'librarian'
    ),
    (
        3,
        4,
        'PDR-2026-0003',
        'Le Thu Ha',
        'reader3@pandora.local',
        4,
        'BC-0007',
        'Design Patterns (GoF)',
        'ACTIVE',
        CURRENT_DATE - 16,
        CURRENT_DATE - 2,
        NULL,
        0,
        'librarian'
    ),
    (
        4,
        5,
        'PDR-2026-0004',
        'Pham Duc Huy',
        'reader4@pandora.local',
        3,
        'BC-0005',
        'Designing Data-Intensive Applications',
        'ACTIVE',
        CURRENT_DATE - 23,
        CURRENT_DATE - 9,
        NULL,
        0,
        'librarian'
    )
ON CONFLICT (id) DO NOTHING;

SELECT setval(pg_get_serial_sequence('loans', 'id'), COALESCE((SELECT MAX(id) FROM loans), 1));
