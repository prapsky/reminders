package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.SessionTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

record DeleteUserSessionsQuery(long userId) {
    Query build() {
        return new Query(
                "DELETE FROM %s WHERE %s = :userId".formatted(TABLE, USER),
                Map.of("userId", String.valueOf(userId)));
    }
}
