package app.reminders;

import static app.reminders.PhoneTable.*;

import java.util.Map;

/** A phone the push service no longer knows. The endpoint is named: the session may have a newer one by now. */
record DeleteGonePhoneQuery(String session, String endpoint) {
    Query build() {
        String sql = "DELETE FROM %s WHERE %s = :session AND %s = :endpoint".formatted(TABLE, SESSION, ENDPOINT);
        return new Query(sql, Map.of("session", session, "endpoint", endpoint));
    }
}
