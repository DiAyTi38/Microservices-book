-- Store distinct lock reasons per card so automated fine locks never overwrite manual librarian locks (H2/H3)
CREATE TABLE IF NOT EXISTS member_card_lock_reasons (
    card_id BIGINT      NOT NULL REFERENCES member_cards (id) ON DELETE CASCADE,
    reason  VARCHAR(64) NOT NULL,
    PRIMARY KEY (card_id, reason)
);

-- Backfill existing LOCKED cards with their existing lock_reason
INSERT INTO member_card_lock_reasons (card_id, reason)
SELECT id, TRIM(lock_reason)
FROM member_cards
WHERE status = 'LOCKED'
  AND lock_reason IS NOT NULL
  AND TRIM(lock_reason) <> ''
ON CONFLICT DO NOTHING;
