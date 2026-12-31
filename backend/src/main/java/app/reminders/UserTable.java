package app.reminders;

/** The names of the users table. */
final class UserTable {
    static final String TABLE = "users";
    static final String ID = "id";
    static final String EMAIL = "email";
    static final String PASSWORD_HASH = "password_hash";

    /** Every column of a user. */
    static final String COLUMNS = String.join(", ", ID, EMAIL, PASSWORD_HASH);

    private UserTable() {}
}
