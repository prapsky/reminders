package app.reminders;

/** The names of the users table. */
final class UserTable {
    static final String TABLE = "users";
    static final String ID = "id";
    static final String EMAIL = "email";
    static final String PASSWORD_HASH = "password_hash";

    /** Goes up with every reset. */
    static final String PASSWORD_VERSION = "password_version";

    /** What signing in needs. */
    static final String COLUMNS = String.join(", ", ID, EMAIL, PASSWORD_HASH, PASSWORD_VERSION);

    private UserTable() {}
}
