package app.reminders;

import static app.reminders.ReminderTable.*;

import java.util.Map;

/**
 * Locks one user's reminders to the end of the transaction. Taken before their deliveries are, which is the order a
 * reminder's deletion takes them in; the sender skips locked reminders.
 */
record LockRemindersQuery(long userId) {
    Query build() {
        return new Query(
                "SELECT %s FROM %s WHERE %s = :userId FOR UPDATE".formatted(ID, TABLE, USER_ID),
                Map.of("userId", userId));
    }
}
