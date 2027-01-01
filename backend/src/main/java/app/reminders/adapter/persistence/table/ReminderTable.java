package app.reminders.adapter.persistence.table;

public final class ReminderTable {
    public static final String TABLE = "reminders";
    public static final String ID = "id";
    public static final String USER_ID = "user_id";
    public static final String TITLE = "title";
    public static final String DESCRIPTION = "description";
    public static final String DUE_AT = "due_at";
    public static final String HANDLED_DUE_AT = "handled_due_at";
    public static final String REQUEST_ID = "request_id";

    public static final String COLUMNS = String.join(", ", ID, TITLE, DESCRIPTION, DUE_AT);

    private ReminderTable() {}
}
