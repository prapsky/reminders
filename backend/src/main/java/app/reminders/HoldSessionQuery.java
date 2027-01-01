package app.reminders;

import static app.reminders.SessionTable.*;

import java.util.Map;

record HoldSessionQuery(String sessionId) {
    Query build() {
        return new Query(
                "SELECT %s FROM %s WHERE %s = :sessionId FOR KEY SHARE".formatted(KEY, TABLE, ID),
                Map.of("sessionId", sessionId));
    }
}
