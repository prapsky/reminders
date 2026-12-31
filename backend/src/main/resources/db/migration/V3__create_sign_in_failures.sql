-- One row per count: email '' counts every email tried from the address. A row means nothing after expires_at.
CREATE TABLE sign_in_failures (
    address    text        NOT NULL,
    email      text        NOT NULL,
    failures   integer     NOT NULL,
    expires_at timestamptz NOT NULL,
    PRIMARY KEY (address, email)
);

CREATE INDEX sign_in_failures_expires_at_idx ON sign_in_failures (expires_at);
