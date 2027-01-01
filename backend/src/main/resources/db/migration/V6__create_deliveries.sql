-- The due_at for which the deliveries have been made; differs from due_at (or is null) while that is still to do, so
-- a reminder given a new time is handled again.
ALTER TABLE reminders ADD COLUMN handled_due_at timestamptz(0);
-- reminders already past are not sent (PLAN.md decision 39)
UPDATE reminders SET handled_due_at = due_at WHERE due_at <= now();
CREATE INDEX reminders_unhandled_due_idx ON reminders (due_at) WHERE handled_due_at IS DISTINCT FROM due_at;

-- One row per notification still to send: a reminder, its due moment and a phone, named by its session so that a
-- renewed subscription gets what was still waiting. The row goes once the push service has answered for good.
CREATE TABLE deliveries (
    reminder_id        bigint      NOT NULL REFERENCES reminders ON DELETE CASCADE,
    due_at             timestamptz(0) NOT NULL,
    session_primary_id char(36)    NOT NULL REFERENCES spring_session ON DELETE CASCADE,
    -- of the endpoint when the row was made: what a busy push service is left out by
    host               text        NOT NULL,
    attempts           integer     NOT NULL DEFAULT 0,
    -- while a sender works on the row, the moment another may take it over
    next_attempt_at    timestamptz NOT NULL,
    PRIMARY KEY (reminder_id, due_at, session_primary_id)
);

CREATE INDEX deliveries_next_attempt_idx ON deliveries (next_attempt_at);
-- ending a session deletes its rows
CREATE INDEX deliveries_session_idx ON deliveries (session_primary_id);
