package app.reminders.adapter.persistence.table;

public final class DeliveryTable {
    public static final String TABLE = "deliveries";
    public static final String REMINDER = "reminder_id";
    public static final String DUE_AT = "due_at";
    public static final String SESSION = "session_primary_id";
    public static final String HOST = "host";
    public static final String ATTEMPTS = "attempts";
    public static final String NEXT_ATTEMPT_AT = "next_attempt_at";

    public static final String KEY = String.join(", ", REMINDER, DUE_AT, SESSION);

    private DeliveryTable() {}
}
