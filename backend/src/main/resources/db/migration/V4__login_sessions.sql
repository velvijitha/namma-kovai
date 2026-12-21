-- =============================================================================
-- V4: login sessions for refresh tokens.
--
-- Every refresh token now belongs to one login session: one browser, from login
-- to logout. When a copied token shows up, only that session ends; the user's
-- other devices never had the token and stay logged in.
-- =============================================================================

ALTER TABLE refresh_tokens ADD COLUMN session_id UUID;

-- Tokens from before V4 cannot be traced back to their login. Giving all of a
-- user's older tokens one shared session keeps the old, stricter rule for them:
-- a copied older token still ends all of that user's older logins.
UPDATE refresh_tokens SET session_id = md5('logins before V4 of user ' || user_id)::uuid;

ALTER TABLE refresh_tokens ALTER COLUMN session_id SET NOT NULL;

CREATE INDEX ix_refresh_tokens_session ON refresh_tokens (session_id);
