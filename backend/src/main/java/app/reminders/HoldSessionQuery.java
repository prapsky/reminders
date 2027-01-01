package app.reminders;

import static app.reminders.SessionTable.*;

import java.util.Map;

/** The key of the session with this id. FOR KEY SHARE: the session cannot be deleted before the transaction ends. */
record HoldSessionQuery(String sessionId) {
    Query build() {
        return new Query(
                "SELECT %s FROM %s WHERE %s = :sessionId FOR KEY SHARE".formatted(KEY, TABLE, ID),
                Map.of("sessionId", sessionId));
    }
}
