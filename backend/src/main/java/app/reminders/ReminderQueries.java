package app.reminders;

import java.time.ZoneOffset;
import java.util.HashMap;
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

    static Query insert(long userId, ReminderInput input) {
        return new Query(
                "INSERT INTO " + TABLE + " (" + String.join(", ", USER_ID, TITLE, DESCRIPTION, DUE_AT) + ")"
                        + " VALUES (:userId, :title, :description, :dueAt) RETURNING " + COLUMNS,
                values(userId, input));
    }

    static Query count(long userId) {
        return new Query("SELECT count(*)" + OF_USER, Map.of("userId", userId));
    }

    /** Earliest first; the id settles equal moments. */
    static Query list(long userId, Paging paging) {
        return new Query(
                "SELECT " + COLUMNS + OF_USER + " ORDER BY " + DUE_AT + ", " + ID + " LIMIT :limit OFFSET :offset",
                Map.of("userId", userId, "limit", paging.limit(), "offset", paging.offset()));
    }

    static Query find(long userId, long id) {
        return new Query("SELECT " + COLUMNS + OF_USER + " AND " + ID + " = :id", Map.of("userId", userId, "id", id));
    }

    /** Every field is replaced. No row comes back when the reminder is not this user's. */
    static Query update(long userId, long id, ReminderInput input) {
        var params = values(userId, input);
        params.put("id", id);
        return new Query(
                "UPDATE " + TABLE + " SET " + TITLE + " = :title, " + DESCRIPTION + " = :description, "
                        + DUE_AT + " = :dueAt WHERE " + USER_ID + " = :userId AND " + ID + " = :id RETURNING " + COLUMNS,
                params);
    }

    /** The row is gone for good. No row is hit when the reminder is not this user's. */
    static Query delete(long userId, long id) {
        return new Query(
                "DELETE" + OF_USER + " AND " + ID + " = :id", Map.of("userId", userId, "id", id));
    }

    private static Map<String, Object> values(long userId, ReminderInput input) {
        var params = new HashMap<String, Object>(); // the description may be null
        params.put("userId", userId);
        params.put("title", input.title());
        params.put("description", input.description());
        params.put("dueAt", input.dueAt().atOffset(ZoneOffset.UTC));
        return params;
    }
}
