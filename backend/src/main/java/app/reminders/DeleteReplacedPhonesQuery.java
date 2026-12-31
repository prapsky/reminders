package app.reminders;

import static app.reminders.PhoneTable.*;

import java.util.Map;

/** What the new phone replaces: the session's phone, and whoever had the endpoint. */
record DeleteReplacedPhonesQuery(String session, String endpoint) {
    Query build() {
        String sql = "DELETE FROM %s WHERE %s = :session OR %s = :endpoint".formatted(TABLE, SESSION, ENDPOINT);
        return new Query(sql, Map.of("session", session, "endpoint", endpoint));
    }
}
