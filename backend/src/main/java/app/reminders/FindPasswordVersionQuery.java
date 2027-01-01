package app.reminders;

import static app.reminders.UserTable.*;

import java.util.Map;

record FindPasswordVersionQuery(long userId) {
    Query build() {
        return new Query(
                "SELECT %s FROM %s WHERE %s = :userId".formatted(PASSWORD_VERSION, TABLE, ID),
                Map.of("userId", userId));
    }
}
