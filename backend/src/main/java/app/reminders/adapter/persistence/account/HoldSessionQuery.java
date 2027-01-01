package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.SessionTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

record HoldSessionQuery(String sessionId) {
    Query build() {
        return new Query(
                "SELECT %s FROM %s WHERE %s = :sessionId FOR KEY SHARE".formatted(KEY, TABLE, ID),
                Map.of("sessionId", sessionId));
    }
}
