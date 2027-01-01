package app.reminders;

/** The names of the deliveries table. */
final class DeliveryTable {
    static final String TABLE = "deliveries";
    static final String REMINDER = "reminder_id";
    static final String DUE_AT = "due_at";
    static final String SESSION = "session_primary_id";
    static final String HOST = "host";
    static final String ATTEMPTS = "attempts";
    static final String NEXT_ATTEMPT_AT = "next_attempt_at";

    /** What makes a row the one it is. */
    static final String KEY = String.join(", ", REMINDER, DUE_AT, SESSION);

    private DeliveryTable() {}
}
