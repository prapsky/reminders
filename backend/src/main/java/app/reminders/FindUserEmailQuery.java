package app.reminders;

import static app.reminders.UserTable.*;

import java.util.Map;

record FindUserEmailQuery(long id) {
    Query build() {
        return new Query("SELECT %s FROM %s WHERE %s = :id".formatted(EMAIL, TABLE, ID), Map.of("id", id));
    }
}
