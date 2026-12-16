-- ============================================================================
-- Pandora Library - Catalog & Inventory Service (S2: pandora_catalog_db)
-- V1: Initial schema for authors, categories, books, and book_copies
-- ============================================================================

CREATE TABLE IF NOT EXISTS authors (
    id          BIGSERIAL    PRIMARY KEY,
    name        VARCHAR(150) NOT NULL,
    nationality VARCHAR(100),
    biography   TEXT,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_authors_name ON authors (name);

CREATE TABLE IF NOT EXISTS categories (
    id          BIGSERIAL    PRIMARY KEY,
    name        VARCHAR(100) NOT NULL UNIQUE,
    slug        VARCHAR(100) NOT NULL UNIQUE,
    ddc_prefix  VARCHAR(20),
    description VARCHAR(500),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS books (
    id              BIGSERIAL    PRIMARY KEY,
    isbn            VARCHAR(20)  NOT NULL UNIQUE,
    title           VARCHAR(255) NOT NULL,
    subtitle        VARCHAR(255),
    author_id       BIGINT       NOT NULL REFERENCES authors (id),
    category_id     BIGINT       NOT NULL REFERENCES categories (id),
    publisher       VARCHAR(150),
    published_year  INTEGER,
    ddc_code        VARCHAR(30)  NOT NULL,
    shelf_location  VARCHAR(100) NOT NULL,
    description     TEXT,
    cover_image_url VARCHAR(500),
    featured        BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_books_published_year CHECK (published_year IS NULL OR (published_year >= 1000 AND published_year <= 2100))
);

CREATE INDEX IF NOT EXISTS idx_books_title ON books (title);
CREATE INDEX IF NOT EXISTS idx_books_author_id ON books (author_id);
CREATE INDEX IF NOT EXISTS idx_books_category_id ON books (category_id);
CREATE INDEX IF NOT EXISTS idx_books_ddc_code ON books (ddc_code);
CREATE INDEX IF NOT EXISTS idx_books_featured ON books (featured);

CREATE TABLE IF NOT EXISTS book_copies (
    id             BIGSERIAL    PRIMARY KEY,
    book_id        BIGINT       NOT NULL REFERENCES books (id),
    barcode        VARCHAR(32)  NOT NULL UNIQUE,
    status         VARCHAR(20)  NOT NULL,
    shelf_location VARCHAR(100),
    condition_note VARCHAR(255),
    acquired_date  DATE         NOT NULL DEFAULT CURRENT_DATE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_book_copies_status CHECK (status IN ('AVAILABLE', 'BORROWED', 'HELD', 'LOST', 'MAINTENANCE'))
);

CREATE INDEX IF NOT EXISTS idx_book_copies_book_id ON book_copies (book_id);
CREATE INDEX IF NOT EXISTS idx_book_copies_status ON book_copies (status);
CREATE INDEX IF NOT EXISTS idx_book_copies_book_status ON book_copies (book_id, status);
