package app.reminders;

import static app.reminders.ReminderTable.*;

import java.util.Map;

/** One user's reminders: the page and its total, because they must share the filter. */
record ListRemindersQuery(long userId) {
    /** Earliest first; the id settles equal moments. */
    Query build(Paging paging) {
        String sql = "SELECT %s FROM %s WHERE %s ORDER BY %s, %s LIMIT :limit OFFSET :offset"
                .formatted(COLUMNS, TABLE, filter(), DUE_AT, ID);
        return new Query(sql, Map.of("userId", userId, "limit", paging.limit(), "offset", paging.offset()));
    }

    Query buildCount() {
        return new Query("SELECT count(*) FROM %s WHERE %s".formatted(TABLE, filter()), Map.of("userId", userId));
    }

    /** Shared by both, so that the page and the total cannot disagree. */
    private static String filter() {
        return USER_ID + " = :userId";
    }
}
