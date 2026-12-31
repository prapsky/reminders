package app.reminders;

import static app.reminders.ReminderTable.*;

import java.util.Map;

record FindReminderQuery(long userId, long id) {
    Query build() {
        String sql = "SELECT %s FROM %s WHERE %s = :userId AND %s = :id".formatted(COLUMNS, TABLE, USER_ID, ID);
        return new Query(sql, Map.of("userId", userId, "id", id));
    }
}
