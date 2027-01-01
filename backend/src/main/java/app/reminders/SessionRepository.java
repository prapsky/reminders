package app.reminders;

import java.util.Optional;

interface SessionRepository {
    /** Until the transaction ends the session cannot be deleted. Empty = no such session. */
    Optional<String> hold(String sessionId);

    void deleteOfUser(long userId);
}
