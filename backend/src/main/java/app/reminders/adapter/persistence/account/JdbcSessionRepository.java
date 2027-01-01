package app.reminders.adapter.persistence.account;

import app.reminders.adapter.persistence.Query;
import app.reminders.application.account.SessionRepository;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The sessions table. Named apart from Spring Session's own bean {@code sessionRepository}. */
@Repository
class JdbcSessionRepository implements SessionRepository {
    private final JdbcClient db;

    JdbcSessionRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    @Override
    public Optional<String> hold(String sessionId) {
        return prepare(new HoldSessionQuery(sessionId).build()).query(String.class).optional();
    }

    @Override
    public void deleteOfUser(long userId) {
        prepare(new DeleteUserSessionsQuery(userId).build()).update();
    }
}
