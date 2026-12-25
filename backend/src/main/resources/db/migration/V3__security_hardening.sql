-- Revocable sessions: only the SHA-256 of each refresh token is stored. Tokens rotate on every use.
CREATE TABLE refresh_token (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT       NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    token_hash  VARCHAR(64)  NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ  NOT NULL,
    revoked_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_token_user ON refresh_token (user_id);

-- 64-bit perceptual hash (dHash) to refuse the same picture being submitted twice
ALTER TABLE photo ADD COLUMN dhash BIGINT;

-- Optimistic locking so a voucher can't be redeemed twice by concurrent requests
ALTER TABLE purchase ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

CREATE INDEX idx_spot_organizer_created ON spot (organizer_id, created_at DESC);
CREATE INDEX idx_reward_user_type_created ON reward_event (user_id, type, created_at DESC);
