package app.reminders.adapter.persistence.table;

public final class PasswordResetTable {
    public static final String TABLE = "password_resets";
    public static final String TOKEN_HASH = "token_hash";
    public static final String USER_ID = "user_id";
    public static final String EXPIRES_AT = "expires_at";
    public static final String USED = "used";

    private PasswordResetTable() {}
}
