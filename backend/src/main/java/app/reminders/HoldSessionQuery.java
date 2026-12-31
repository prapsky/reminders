package app.reminders;

import java.util.Map;

/**
 * The key of the session with this id (Spring Session's own table). FOR KEY SHARE: the session cannot be deleted
 * before the transaction ends.
 */
record HoldSessionQuery(String sessionId) {
    Query build() {
        return new Query(
                "SELECT primary_id FROM spring_session WHERE session_id = :sessionId FOR KEY SHARE",
                Map.of("sessionId", sessionId));
    }
}
