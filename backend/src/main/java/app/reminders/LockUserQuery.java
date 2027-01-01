package app.reminders;

import static app.reminders.UserTable.*;

import java.util.Map;

/**
 * Locks the user to the end of the transaction. Whatever would add a row that points at them (a reminder, a session,
 * a reset link) waits, and then finds the user as this transaction left them. A counted sign-in points at no user and
 * does not wait.
 */
record LockUserQuery(long userId) {
    Query build() {
        return new Query(
                "SELECT %1$s FROM %2$s WHERE %1$s = :userId FOR UPDATE".formatted(ID, TABLE), Map.of("userId", userId));
    }
}
