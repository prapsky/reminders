package app.reminders;

/** The names of the password_resets table. */
final class PasswordResetTable {
    static final String TABLE = "password_resets";
    static final String TOKEN_HASH = "token_hash";
    static final String USER_ID = "user_id";
    static final String EXPIRES_AT = "expires_at";
    static final String USED = "used";

    private PasswordResetTable() {}
}
