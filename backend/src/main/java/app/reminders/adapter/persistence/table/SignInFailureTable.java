package app.reminders.adapter.persistence.table;

public final class SignInFailureTable {
    public static final String TABLE = "sign_in_failures";
    public static final String ADDRESS = "address";
    public static final String EMAIL = "email";
    public static final String FAILURES = "failures";
    public static final String EXPIRES_AT = "expires_at";

    /** The email as it is stored and looked up: the same folding as the unique index on users. */
    public static final String FOLDED_EMAIL = "lower(CAST(:email AS text) COLLATE pg_c_utf8)";

    private SignInFailureTable() {}
}
