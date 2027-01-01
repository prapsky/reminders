package app.reminders.adapter.persistence.account;

import app.reminders.adapter.persistence.Query;
import app.reminders.application.account.SignInFailureRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Counts of failed sign-ins. An email of "" is the count of the whole address, and "sign-up" that of its sign-ups;
 * capitals make no difference.
 */
@Repository
class JdbcSignInFailureRepository implements SignInFailureRepository {
    private final JdbcClient db;

    JdbcSignInFailureRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    @Override
    public boolean count(String address, String email, int limit, Instant now, Instant until) {
        return prepare(new CountSignInAttemptQuery(address, email, limit, now, until).build()).update() > 0;
    }

    @Override
    public Instant expiresAt(String address, String email) {
        return prepare(new FindSignInFailureExpiryQuery(address, email).build())
                .query(OffsetDateTime.class)
                .single()
                .toInstant();
    }

    @Override
    public void forget(String address, String email) {
        prepare(new ForgetSignInFailuresQuery(address, email).build()).update();
    }

    @Override
    public void uncount(String address, String email) {
        prepare(new UncountSignInFailureQuery(address, email).build()).update();
    }

    @Override
    public void forgetUser(long userId) {
        prepare(new DeleteUserSignInFailuresQuery(userId).build()).update();
    }

    @Override
    public void deleteExpired(Instant now) {
        prepare(new DeleteExpiredSignInFailuresQuery(now).build()).update();
    }
}
