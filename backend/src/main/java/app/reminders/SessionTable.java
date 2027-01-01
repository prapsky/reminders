package app.reminders;

/** The names of the sessions table (Spring Session's own). */
final class SessionTable {
    static final String TABLE = "spring_session";
    /** Stays the same for the life of a session; what a phone and a delivery point at. */
    static final String KEY = "primary_id";
    static final String ID = "session_id";
    static final String USER = "principal_name";
    /** Milliseconds since 1970. */
    static final String EXPIRY = "expiry_time";

    private SessionTable() {}
}
