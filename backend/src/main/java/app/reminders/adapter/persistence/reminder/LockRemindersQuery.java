package app.reminders.adapter.persistence.reminder;

import static app.reminders.adapter.persistence.table.ReminderTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

/** Lock reminders before their deliveries: a reminder's deletion takes them in that order. */
record LockRemindersQuery(long userId) {
    Query build() {
        return new Query(
                "SELECT %s FROM %s WHERE %s = :userId FOR UPDATE".formatted(ID, TABLE, USER_ID),
                Map.of("userId", userId));
    }
}
