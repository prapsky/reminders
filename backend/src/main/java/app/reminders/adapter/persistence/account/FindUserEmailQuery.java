package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.UserTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

record FindUserEmailQuery(long id) {
    Query build() {
        return new Query("SELECT %s FROM %s WHERE %s = :id".formatted(EMAIL, TABLE, ID), Map.of("id", id));
    }
}
