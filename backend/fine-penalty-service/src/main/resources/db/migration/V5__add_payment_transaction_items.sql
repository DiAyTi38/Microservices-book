-- Allow batch payment transactions covering multiple fines under one reference_code
ALTER TABLE payment_transactions
    ALTER COLUMN fine_id DROP NOT NULL;

CREATE TABLE IF NOT EXISTS payment_transaction_items (
    id             BIGSERIAL PRIMARY KEY,
    transaction_id BIGINT    NOT NULL REFERENCES payment_transactions (id) ON DELETE CASCADE,
    fine_id        BIGINT    NOT NULL REFERENCES fines (id),
    amount_paid    BIGINT    NOT NULL CHECK (amount_paid >= 0),
    CONSTRAINT uq_payment_tx_item_fine UNIQUE (fine_id)
);

CREATE INDEX IF NOT EXISTS idx_payment_tx_items_tx_id ON payment_transaction_items (transaction_id);

-- Backfill historical single-fine transactions into payment_transaction_items
INSERT INTO payment_transaction_items (transaction_id, fine_id, amount_paid)
SELECT id, fine_id, amount_paid
FROM payment_transactions
WHERE fine_id IS NOT NULL
ON CONFLICT (fine_id) DO NOTHING;
