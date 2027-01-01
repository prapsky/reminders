package app.reminders;

import static app.reminders.SessionTable.*;

import java.util.Map;

record DeleteUserSessionsQuery(long userId) {
    Query build() {
        return new Query(
                "DELETE FROM %s WHERE %s = :userId".formatted(TABLE, USER),
                Map.of("userId", String.valueOf(userId)));
    }
}
