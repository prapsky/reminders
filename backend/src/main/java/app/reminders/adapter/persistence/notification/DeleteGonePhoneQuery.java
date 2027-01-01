package app.reminders.adapter.persistence.notification;

import static app.reminders.adapter.persistence.table.PhoneTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

record DeleteGonePhoneQuery(String session, String endpoint) {
    Query build() {
        String sql = "DELETE FROM %s WHERE %s = :session AND %s = :endpoint".formatted(TABLE, SESSION, ENDPOINT);
        return new Query(sql, Map.of("session", session, "endpoint", endpoint));
    }
}
