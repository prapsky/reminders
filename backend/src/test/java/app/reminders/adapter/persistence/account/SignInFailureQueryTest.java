package app.reminders.adapter.persistence.account;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.adapter.persistence.Query;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SignInFailureQueryTest {
    private static final String EMAIL = "lower(CAST(:email AS text) COLLATE pg_c_utf8)";
    private static final Map<String, Object> KEY = Map.of("address", "1.2.3.4", "email", "a@b.c");
    private static final Instant NOW = Instant.parse("2027-01-11T09:00:00Z");
    private static final Instant UNTIL = Instant.parse("2027-01-11T09:15:00Z");

    @Test
    void anAttemptIsCountedInOneStatement() {
        assertThat(new CountSignInAttemptQuery("1.2.3.4", "a@b.c", 5, NOW, UNTIL).build()).isEqualTo(new Query(
                "INSERT INTO sign_in_failures AS f (address, email, failures, expires_at)\n"
                        + "VALUES (:address, " + EMAIL + ", 1, :until)\n"
                        + "ON CONFLICT (address, email) DO UPDATE SET\n"
                        + "    failures = CASE WHEN f.expires_at <= :now THEN 1 ELSE f.failures + 1 END,\n"
                        + "    expires_at = CASE WHEN f.expires_at <= :now OR f.failures + 1 = :limit\n"
                        + "                      THEN excluded.expires_at ELSE f.expires_at END\n"
                        + "WHERE f.expires_at <= :now OR f.failures < :limit\n",
                Map.of("address", "1.2.3.4", "email", "a@b.c", "limit", 5,
                        "now", NOW.atOffset(ZoneOffset.UTC), "until", UNTIL.atOffset(ZoneOffset.UTC))));
    }

    @Test
    void oneCountIsReadForgottenOrTakenBackByAddressAndEmail() {
        String where = " WHERE address = :address AND email = " + EMAIL;

        assertThat(new FindSignInFailureExpiryQuery("1.2.3.4", "a@b.c").build())
                .isEqualTo(new Query("SELECT expires_at FROM sign_in_failures" + where, KEY));
        assertThat(new ForgetSignInFailuresQuery("1.2.3.4", "a@b.c").build())
                .isEqualTo(new Query("DELETE FROM sign_in_failures" + where, KEY));
        assertThat(new UncountSignInFailureQuery("1.2.3.4", "a@b.c").build()).isEqualTo(new Query(
                "UPDATE sign_in_failures SET failures = failures - 1" + where + " AND failures > 0", KEY));
    }

    @Test
    void theCleanUpSkipsLockedRows() {
        assertThat(new DeleteExpiredSignInFailuresQuery(NOW).build()).isEqualTo(new Query(
                "DELETE FROM sign_in_failures WHERE (address, email) IN\n"
                        + "    (SELECT address, email FROM sign_in_failures WHERE expires_at <= :now"
                        + " FOR UPDATE SKIP LOCKED)\n",
                Map.of("now", NOW.atOffset(ZoneOffset.UTC))));
    }

    @Test
    void theFailuresOfOneUsersEmailAreDeletedFromEveryAddress() {
        assertThat(new DeleteUserSignInFailuresQuery(7).build()).isEqualTo(new Query(
                "DELETE FROM sign_in_failures WHERE email = (SELECT lower(email COLLATE pg_c_utf8) FROM users"
                        + " WHERE id = :userId)",
                Map.of("userId", 7L)));
    }
}
