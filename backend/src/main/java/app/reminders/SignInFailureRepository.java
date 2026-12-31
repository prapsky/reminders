package app.reminders;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Counts of failed sign-ins. An email of "" is the count of the whole address; capitals make no difference. */
@Repository
class SignInFailureRepository {
    // the same folding as the unique index on users
    private static final String EMAIL = "lower(CAST(:email AS text) COLLATE pg_c_utf8)";

    private final JdbcClient db;

    SignInFailureRepository(JdbcClient db) {
        this.db = db;
    }

    /**
     * Counts one more attempt, unless the count is at the limit already (false). The count lasts until
     * {@code until} from its first attempt, and again from the one that reaches the limit. One statement, so
     * that attempts at the same moment queue on the row.
     */
    boolean count(String address, String email, int limit, Instant now, Instant until) {
        return db.sql("""
                INSERT INTO sign_in_failures AS f (address, email, failures, expires_at)
                VALUES (:address, %s, 1, :until)
                ON CONFLICT (address, email) DO UPDATE SET
                    failures = CASE WHEN f.expires_at <= :now THEN 1 ELSE f.failures + 1 END,
                    expires_at = CASE WHEN f.expires_at <= :now OR f.failures + 1 = :limit
                                      THEN excluded.expires_at ELSE f.expires_at END
                WHERE f.expires_at <= :now OR f.failures < :limit
                """.formatted(EMAIL))
                .param("address", address)
                .param("email", email)
                .param("limit", limit)
                .param("now", utc(now))
                .param("until", utc(until))
                .update() > 0;
    }

    Instant expiresAt(String address, String email) {
        return db.sql("SELECT expires_at FROM sign_in_failures WHERE address = :address AND email = " + EMAIL)
                .param("address", address)
                .param("email", email)
                .query(OffsetDateTime.class)
                .single()
                .toInstant();
    }

    void forget(String address, String email) {
        db.sql("DELETE FROM sign_in_failures WHERE address = :address AND email = " + EMAIL)
                .param("address", address)
                .param("email", email)
                .update();
    }

    void uncount(String address, String email) {
        db.sql("UPDATE sign_in_failures SET failures = failures - 1 WHERE address = :address AND email = " + EMAIL
                        + " AND failures > 0")
                .param("address", address)
                .param("email", email)
                .update();
    }

    /** Skips rows another request holds, so that the clean-up never waits and cannot deadlock. */
    void deleteExpired(Instant now) {
        db.sql("""
                DELETE FROM sign_in_failures WHERE (address, email) IN
                    (SELECT address, email FROM sign_in_failures WHERE expires_at <= :now FOR UPDATE SKIP LOCKED)
                """)
                .param("now", utc(now))
                .update();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
