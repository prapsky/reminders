package app.reminders;

import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The reset links. Of a link's token only the hash is ever here. */
@Repository
class PasswordResetRepository {
    private final JdbcClient db;

    PasswordResetRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    /** False = the user has had {@code limit} links that have not expired yet, and gets no other. */
    boolean create(byte[] tokenHash, long userId, Instant now, Instant expiresAt, int limit) {
        return prepare(new InsertPasswordResetQuery(tokenHash, userId, now, expiresAt, limit).build()).update() > 0;
    }

    /** Empty = no link with this hash works. */
    Optional<Long> findUser(byte[] tokenHash, Instant now) {
        return prepare(new FindPasswordResetUserQuery(tokenHash, now).build()).query(Long.class).optional();
    }

    /** False = the link does not work: unknown, used or expired. */
    boolean use(byte[] tokenHash, Instant now) {
        return prepare(new UsePasswordResetQuery(tokenHash, now).build()).update() > 0;
    }

    void useAll(long userId) {
        prepare(new UseUserPasswordResetsQuery(userId).build()).update();
    }

    void deleteExpired(Instant now) {
        prepare(new DeleteExpiredPasswordResetsQuery(now).build()).update();
    }
}
