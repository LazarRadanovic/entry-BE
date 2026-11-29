-- Email verification + password reset.
-- Accounts that existed before this migration are treated as verified.
ALTER TABLE app_user ADD COLUMN email_verified_at TIMESTAMPTZ;
UPDATE app_user SET email_verified_at = created_at;

-- One-time tokens sent by email. Only a SHA-256 hash of the token is stored.
CREATE TABLE email_token (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    purpose    VARCHAR(20) NOT NULL CHECK (purpose IN ('VERIFY_EMAIL', 'RESET_PASSWORD')),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_email_token_user_purpose ON email_token (user_id, purpose, created_at DESC);
