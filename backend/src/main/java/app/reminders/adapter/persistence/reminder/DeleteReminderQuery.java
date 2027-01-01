package app.reminders.adapter.persistence.reminder;

import static app.reminders.adapter.persistence.table.ReminderTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

record DeleteReminderQuery(long userId, long id) {
    Query build() {
        String sql = "DELETE FROM %s WHERE %s = :userId AND %s = :id".formatted(TABLE, USER_ID, ID);
        return new Query(sql, Map.of("userId", userId, "id", id));
    }
}
