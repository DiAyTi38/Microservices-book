-- ============================================================================
-- Pandora Library - Catalog & Inventory Service (S2: pandora_catalog_db)
-- V3: Atomic sequence for auto-generated physical copy barcodes (BC-0031+)
-- ============================================================================

CREATE SEQUENCE IF NOT EXISTS book_copy_barcode_seq START WITH 31 INCREMENT BY 1;

SELECT setval(
    'book_copy_barcode_seq',
    GREATEST(
        30,
        COALESCE((
            SELECT MAX(CAST(SUBSTRING(barcode FROM 4) AS BIGINT))
            FROM book_copies
            WHERE barcode ~ '^BC-[0-9]+$'
        ), 30)
    ),
    true
);
