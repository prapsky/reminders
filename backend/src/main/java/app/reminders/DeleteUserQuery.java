package app.reminders;

import static app.reminders.UserTable.*;

import java.util.Map;

record DeleteUserQuery(long userId) {
    Query build() {
        return new Query("DELETE FROM %s WHERE %s = :userId".formatted(TABLE, ID), Map.of("userId", userId));
    }
}
