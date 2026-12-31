CREATE TABLE reminders (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    title       text   NOT NULL CHECK (char_length(title) <= 100 AND btrim(title) <> ''),
    -- null when there is none, never ''
    description text   CHECK (char_length(description) BETWEEN 1 AND 1000),
    -- whole seconds, so that the API always writes the moment as the contract does
    due_at      timestamptz(0) NOT NULL
);

-- one user's list, in its order
CREATE INDEX reminders_user_due_idx ON reminders (user_id, due_at, id);
