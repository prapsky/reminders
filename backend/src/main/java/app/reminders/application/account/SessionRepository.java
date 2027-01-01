package app.reminders.application.account;

import java.util.Optional;

public interface SessionRepository {
    /** Until the transaction ends the session cannot be deleted. Empty = no such session. */
    Optional<String> hold(String sessionId);

    void deleteOfUser(long userId);
}
