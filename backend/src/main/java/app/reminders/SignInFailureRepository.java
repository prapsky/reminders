package app.reminders;

import java.time.Instant;
import java.time.OffsetDateTime;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Counts of failed sign-ins. An email of "" is the count of the whole address; capitals make no difference. */
@Repository
class SignInFailureRepository {
    private final JdbcClient db;

    SignInFailureRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    /** Counts one more attempt, unless the count is at the limit already (false). */
    boolean count(String address, String email, int limit, Instant now, Instant until) {
        return prepare(new CountSignInAttemptQuery(address, email, limit, now, until).build()).update() > 0;
    }

    Instant expiresAt(String address, String email) {
        return prepare(new FindSignInFailureExpiryQuery(address, email).build())
                .query(OffsetDateTime.class)
                .single()
                .toInstant();
    }

    void forget(String address, String email) {
        prepare(new ForgetSignInFailuresQuery(address, email).build()).update();
    }

    void uncount(String address, String email) {
        prepare(new UncountSignInFailureQuery(address, email).build()).update();
    }

    void forgetUser(long userId) {
        prepare(new DeleteUserSignInFailuresQuery(userId).build()).update();
    }

    void deleteExpired(Instant now) {
        prepare(new DeleteExpiredSignInFailuresQuery(now).build()).update();
    }
}
