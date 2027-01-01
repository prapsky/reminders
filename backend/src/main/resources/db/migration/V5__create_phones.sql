-- The browser push subscriptions to notify. The user is the session's (spring_session.principal_name), and a phone
-- goes when its session does: sign-out, password reset, account deletion, expiry. One phone per session and one
-- session per endpoint (PLAN.md decision 31).
CREATE TABLE phones (
    session_primary_id char(36) PRIMARY KEY REFERENCES spring_session ON DELETE CASCADE,
    endpoint           text NOT NULL UNIQUE,
    p256dh             text NOT NULL,
    auth               text NOT NULL
);
