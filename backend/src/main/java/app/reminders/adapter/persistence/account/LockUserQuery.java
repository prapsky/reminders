package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.UserTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

/**
 * Adding a row that points at the user (reminder, session, reset link) waits on this lock through its foreign key.
 * A counted sign-in points at no user and does not wait.
 */
record LockUserQuery(long userId) {
    Query build() {
        return new Query(
                "SELECT %1$s FROM %2$s WHERE %1$s = :userId FOR UPDATE".formatted(ID, TABLE), Map.of("userId", userId));
    }
}
