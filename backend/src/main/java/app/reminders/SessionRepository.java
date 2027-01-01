package app.reminders;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The sessions table. Named apart from Spring Session's own bean {@code sessionRepository}. */
@Repository("sessionTableRepository")
class SessionRepository {
    private final JdbcClient db;

    SessionRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    /**
     * The session's key, and until the transaction ends the session cannot be deleted. Empty = there is no such
     * session (any more).
     */
    Optional<String> hold(String sessionId) {
        return prepare(new HoldSessionQuery(sessionId).build()).query(String.class).optional();
    }

    void deleteOfUser(long userId) {
        prepare(new DeleteUserSessionsQuery(userId).build()).update();
    }
}
