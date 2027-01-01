package app.reminders.adapter.persistence.reminder;

import static app.reminders.adapter.persistence.table.ReminderTable.*;

import app.reminders.adapter.persistence.Query;
import app.reminders.application.reminder.Paging;
import java.util.Map;

record ListRemindersQuery(long userId) {
    Query build(Paging paging) {
        String sql = "SELECT %s FROM %s WHERE %s ORDER BY %s, %s LIMIT :limit OFFSET :offset"
                .formatted(COLUMNS, TABLE, filter(), DUE_AT, ID);
        return new Query(sql, Map.of("userId", userId, "limit", paging.limit(), "offset", paging.offset()));
    }

    Query buildCount() {
        return new Query("SELECT count(*) FROM %s WHERE %s".formatted(TABLE, filter()), Map.of("userId", userId));
    }

    private static String filter() {
        return USER_ID + " = :userId";
    }
}
