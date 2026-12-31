package app.reminders;

/** The names of the reminders table. */
final class ReminderTable {
    static final String TABLE = "reminders";
    static final String ID = "id";
    static final String USER_ID = "user_id";
    static final String TITLE = "title";
    static final String DESCRIPTION = "description";
    static final String DUE_AT = "due_at";

    /** Shared by every statement that returns a reminder. */
    static final String COLUMNS = String.join(", ", ID, TITLE, DESCRIPTION, DUE_AT);

    private ReminderTable() {}
}
