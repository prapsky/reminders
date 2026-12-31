package app.reminders;

import java.util.Map;

/** Every statement on the reminders table, without a database. */
final class ReminderQueries {
    static final String TABLE = "reminders";
    static final String ID = "id";
    static final String USER_ID = "user_id";
    static final String TITLE = "title";
    static final String DESCRIPTION = "description";
    static final String DUE_AT = "due_at";

    private static final String COLUMNS = String.join(", ", ID, TITLE, DESCRIPTION, DUE_AT);
    /** Shared by the list and the count, so that the page and the total cannot disagree. */
    private static final String OF_USER = " FROM " + TABLE + " WHERE " + USER_ID + " = :userId";

    /** One statement and its values. */
    record Query(String sql, Map<String, Object> params) {}

    private ReminderQueries() {}

    static Query count(long userId) {
        return new Query("SELECT count(*)" + OF_USER, Map.of("userId", userId));
    }

    /** Earliest first; the id settles equal moments. */
    static Query list(long userId, Paging paging) {
        return new Query(
                "SELECT " + COLUMNS + OF_USER + " ORDER BY " + DUE_AT + ", " + ID + " LIMIT :limit OFFSET :offset",
                Map.of("userId", userId, "limit", paging.limit(), "offset", paging.offset()));
    }
}
