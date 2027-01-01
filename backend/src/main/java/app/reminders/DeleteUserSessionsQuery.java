package app.reminders;

import static app.reminders.SessionTable.*;

import java.util.Map;

/** Every session of one user; each one's attributes, phone and deliveries go with it. */
record DeleteUserSessionsQuery(long userId) {
    Query build() {
        return new Query(
                "DELETE FROM %s WHERE %s = :userId".formatted(TABLE, USER),
                Map.of("userId", String.valueOf(userId)));
    }
}
