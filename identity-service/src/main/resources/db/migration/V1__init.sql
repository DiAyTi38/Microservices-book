CREATE TABLE IF NOT EXISTS roles (
    id   BIGSERIAL PRIMARY KEY,
    name VARCHAR(30) NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS users (
    id            BIGSERIAL PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name     VARCHAR(100) NOT NULL,
    email         VARCHAR(100) NOT NULL UNIQUE,
    phone         VARCHAR(20),
    role_id       BIGINT       NOT NULL REFERENCES roles (id),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_users_role_id ON users (role_id);

CREATE TABLE IF NOT EXISTS member_cards (
    id          BIGSERIAL PRIMARY KEY,
    card_number VARCHAR(30) NOT NULL UNIQUE,
    user_id     BIGINT      NOT NULL REFERENCES users (id),
    status      VARCHAR(20) NOT NULL,
    issued_date DATE        NOT NULL,
    expiry_date DATE        NOT NULL,
    lock_reason VARCHAR(255),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_member_cards_status CHECK (status IN ('ACTIVE', 'LOCKED', 'EXPIRED'))
);

CREATE INDEX IF NOT EXISTS idx_member_cards_status ON member_cards (status);
CREATE INDEX IF NOT EXISTS idx_member_cards_user_id ON member_cards (user_id);

INSERT INTO roles (name)
VALUES ('READER'), ('LIBRARIAN'), ('ADMIN')
ON CONFLICT (name) DO NOTHING;
