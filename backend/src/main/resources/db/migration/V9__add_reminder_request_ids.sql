-- The requestId a create was sent with, so that a repeat changes that reminder instead of making another (PLAN.md
-- decision 51). null when none was sent, as for the reminders there already. The index leaves those out, so that the
-- planner does not take it for reading a user's list.
ALTER TABLE reminders ADD COLUMN request_id uuid;
CREATE UNIQUE INDEX reminders_user_request_idx ON reminders (user_id, request_id)
    WHERE request_id IS NOT NULL;
