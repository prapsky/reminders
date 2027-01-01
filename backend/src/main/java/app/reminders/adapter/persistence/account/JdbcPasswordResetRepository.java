package app.reminders.adapter.persistence.account;

import app.reminders.adapter.persistence.Query;
import app.reminders.application.account.PasswordResetRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPasswordResetRepository implements PasswordResetRepository {
    private final JdbcClient db;

    JdbcPasswordResetRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    @Override
    public boolean create(byte[] tokenHash, long userId, Instant now, Instant expiresAt, int limit) {
        return prepare(new InsertPasswordResetQuery(tokenHash, userId, now, expiresAt, limit).build()).update() > 0;
    }

    @Override
    public Optional<Long> findUser(byte[] tokenHash, Instant now) {
        return prepare(new FindPasswordResetUserQuery(tokenHash, now).build()).query(Long.class).optional();
    }

    @Override
    public boolean use(byte[] tokenHash, Instant now) {
        return prepare(new UsePasswordResetQuery(tokenHash, now).build()).update() > 0;
    }

    @Override
    public void useAll(long userId) {
        prepare(new UseUserPasswordResetsQuery(userId).build()).update();
    }

    @Override
    public void deleteExpired(Instant now) {
        prepare(new DeleteExpiredPasswordResetsQuery(now).build()).update();
    }
}
