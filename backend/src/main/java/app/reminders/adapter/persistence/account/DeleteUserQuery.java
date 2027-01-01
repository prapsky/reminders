package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.UserTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

record DeleteUserQuery(long userId) {
    Query build() {
        return new Query("DELETE FROM %s WHERE %s = :userId".formatted(TABLE, ID), Map.of("userId", userId));
    }
}
