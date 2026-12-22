-- ============================================================================
-- Pandora Library - Identity Service (S1: pandora_identity_db)
-- V2: Unique card-per-user constraint & cross-DB aligned demo accounts (IDs 1..5)
-- Default credentials:
--   librarian / Librarian@2026 (LIBRARIAN)
--   reader1..reader4 / Reader@2026 (READER)
-- ============================================================================

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uq_member_cards_user_id'
    ) THEN
        ALTER TABLE member_cards
            ADD CONSTRAINT uq_member_cards_user_id UNIQUE (user_id);
    END IF;
END
$$;

INSERT INTO users (id, username, password_hash, full_name, email, phone, role_id)
VALUES (
    1,
    'librarian',
    '$2a$10$Zo6Lx2SZmsVkKbVvnXb8e.ohsV3iTS2V01Qgkpych9TIzNyz2h6va',
    'Pandora Head Librarian',
    'librarian@pandora.local',
    '0900000001',
    (SELECT id FROM roles WHERE name = 'LIBRARIAN')
)
ON CONFLICT (username) DO NOTHING;

INSERT INTO users (id, username, password_hash, full_name, email, phone, role_id)
VALUES
    (
        2,
        'reader1',
        '$2a$10$a.t6C3wPTWqpqxXyFwm2dOkMFiHMRHxDCltdkg07VGunLGOxzhKMi',
        'Nguyen Minh Anh',
        'reader1@pandora.local',
        '0901000001',
        (SELECT id FROM roles WHERE name = 'READER')
    ),
    (
        3,
        'reader2',
        '$2a$10$a.t6C3wPTWqpqxXyFwm2dOkMFiHMRHxDCltdkg07VGunLGOxzhKMi',
        'Tran Quoc Bao',
        'reader2@pandora.local',
        '0901000002',
        (SELECT id FROM roles WHERE name = 'READER')
    ),
    (
        4,
        'reader3',
        '$2a$10$a.t6C3wPTWqpqxXyFwm2dOkMFiHMRHxDCltdkg07VGunLGOxzhKMi',
        'Le Thu Ha',
        'reader3@pandora.local',
        '0901000003',
        (SELECT id FROM roles WHERE name = 'READER')
    ),
    (
        5,
        'reader4',
        '$2a$10$a.t6C3wPTWqpqxXyFwm2dOkMFiHMRHxDCltdkg07VGunLGOxzhKMi',
        'Pham Duc Huy',
        'reader4@pandora.local',
        '0901000004',
        (SELECT id FROM roles WHERE name = 'READER')
    )
ON CONFLICT (id) DO NOTHING;

INSERT INTO member_cards (id, card_number, user_id, status, issued_date, expiry_date, lock_reason)
VALUES
    (1, 'PDR-2026-0001', 2, 'ACTIVE', CURRENT_DATE - 90,  CURRENT_DATE + 275, NULL),
    (2, 'PDR-2026-0002', 3, 'ACTIVE', CURRENT_DATE - 120, CURRENT_DATE + 245, NULL),
    (3, 'PDR-2026-0003', 4, 'ACTIVE', CURRENT_DATE - 60,  CURRENT_DATE + 305, NULL),
    (4, 'PDR-2026-0004', 5, 'LOCKED', CURRENT_DATE - 150, CURRENT_DATE + 215, 'OVERDUE_FINE')
ON CONFLICT (card_number) DO NOTHING;

SELECT setval(pg_get_serial_sequence('users', 'id'), COALESCE((SELECT MAX(id) FROM users), 1));
SELECT setval(pg_get_serial_sequence('member_cards', 'id'), COALESCE((SELECT MAX(id) FROM member_cards), 1));
