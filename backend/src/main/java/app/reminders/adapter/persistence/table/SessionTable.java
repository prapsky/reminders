package app.reminders.adapter.persistence.table;

public final class SessionTable {
    public static final String TABLE = "spring_session";
    /** Stays the same for the life of a session; what a phone and a delivery point at. */
    public static final String KEY = "primary_id";
    public static final String ID = "session_id";
    public static final String USER = "principal_name";
    /** Milliseconds since 1970. */
    public static final String EXPIRY = "expiry_time";

    private SessionTable() {}
}
