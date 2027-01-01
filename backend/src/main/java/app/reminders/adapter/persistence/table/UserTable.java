package app.reminders.adapter.persistence.table;

public final class UserTable {
    public static final String TABLE = "users";
    public static final String ID = "id";
    public static final String EMAIL = "email";
    public static final String PASSWORD_HASH = "password_hash";

    public static final String PASSWORD_VERSION = "password_version";

    public static final String COLUMNS = String.join(", ", ID, EMAIL, PASSWORD_HASH, PASSWORD_VERSION);

    private UserTable() {}
}
