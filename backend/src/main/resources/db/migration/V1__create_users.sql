CREATE TABLE users (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         text   NOT NULL,
    password_hash text   NOT NULL
);

-- one account per email whatever the capitals; pg_c_utf8 folds non-ASCII letters too, on every machine
CREATE UNIQUE INDEX users_email_key ON users (lower(email COLLATE pg_c_utf8));
