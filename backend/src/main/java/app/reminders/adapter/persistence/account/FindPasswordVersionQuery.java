package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.UserTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

record FindPasswordVersionQuery(long userId) {
    Query build() {
        return new Query(
                "SELECT %s FROM %s WHERE %s = :userId".formatted(PASSWORD_VERSION, TABLE, ID),
                Map.of("userId", userId));
    }
}
