package app.reminders;

/** The names of the reminders table. */
final class ReminderTable {
    static final String TABLE = "reminders";
    static final String ID = "id";
    static final String USER_ID = "user_id";
    static final String TITLE = "title";
    static final String DESCRIPTION = "description";
    static final String DUE_AT = "due_at";
    static final String HANDLED_DUE_AT = "handled_due_at";
    static final String REQUEST_ID = "request_id";

    /** Shared by every statement that returns a reminder. */
    static final String COLUMNS = String.join(", ", ID, TITLE, DESCRIPTION, DUE_AT);

    private ReminderTable() {}
}
