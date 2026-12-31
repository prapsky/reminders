package app.reminders;

/** The names of the sign_in_failures table. */
final class SignInFailureTable {
    static final String TABLE = "sign_in_failures";
    static final String ADDRESS = "address";
    static final String EMAIL = "email";
    static final String FAILURES = "failures";
    static final String EXPIRES_AT = "expires_at";

    /** The email as it is stored and looked up: the same folding as the unique index on users. */
    static final String FOLDED_EMAIL = "lower(CAST(:email AS text) COLLATE pg_c_utf8)";

    private SignInFailureTable() {}
}
