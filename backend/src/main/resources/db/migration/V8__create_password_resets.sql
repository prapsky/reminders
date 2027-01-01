-- The reset links that were mailed. Only a hash of the token is kept. A used link stays until it expires, so that
-- it still counts towards the mails of the last hour (PLAN.md decision 46).
CREATE TABLE password_resets (
    token_hash bytea       PRIMARY KEY,
    user_id    bigint      NOT NULL REFERENCES users ON DELETE CASCADE,
    expires_at timestamptz NOT NULL,
    used       boolean     NOT NULL DEFAULT false
);

CREATE INDEX password_resets_user_idx ON password_resets (user_id, expires_at);
CREATE INDEX password_resets_expires_at_idx ON password_resets (expires_at);

-- One row per request for a link that was let through, to limit them per network address.
CREATE TABLE password_reset_requests (
    id         bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    address    text        NOT NULL,
    expires_at timestamptz NOT NULL
);

CREATE INDEX password_reset_requests_address_idx ON password_reset_requests (address, expires_at);
CREATE INDEX password_reset_requests_expires_at_idx ON password_reset_requests (expires_at);

-- Goes up with every reset. A session keeps the number its password was checked against, and one with an older
-- number counts no more: also one stored after the reset had ended the others.
ALTER TABLE users ADD COLUMN password_version integer NOT NULL DEFAULT 0;
