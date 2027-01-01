package app.reminders;

import static app.reminders.UserTable.*;

import java.util.Map;

/**
 * Locks the user to the end of the transaction. Whatever would add a row for them (a reminder, a session, a counted
 * sign-in) waits, and then finds no user.
 */
record LockUserQuery(long userId) {
    Query build() {
        return new Query(
                "SELECT %1$s FROM %2$s WHERE %1$s = :userId FOR UPDATE".formatted(ID, TABLE), Map.of("userId", userId));
    }
}
