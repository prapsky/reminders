package app.reminders;

import static app.reminders.PhoneTable.*;

import java.util.Map;

record DeleteReplacedPhonesQuery(String session, String endpoint) {
    Query build() {
        String sql = "DELETE FROM %s WHERE %s = :session OR %s = :endpoint".formatted(TABLE, SESSION, ENDPOINT);
        return new Query(sql, Map.of("session", session, "endpoint", endpoint));
    }
}
