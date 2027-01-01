package app.reminders.adapter.persistence.account;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.adapter.persistence.Query;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PasswordResetQueryTest {
    private static final byte[] HASH = {1, 2, 3};
    private static final Instant NOW = Instant.parse("2027-01-11T09:00:00Z");
    private static final Instant LATER = Instant.parse("2027-01-11T10:00:00Z");
    private static final OffsetDateTime NOW_UTC = OffsetDateTime.parse("2027-01-11T09:00:00Z");
    private static final OffsetDateTime LATER_UTC = OffsetDateTime.parse("2027-01-11T10:00:00Z");

    @Test
    void aLinkIsStoredOnlyBelowTheLimit() {
        assertThat(new InsertPasswordResetQuery(HASH, 7, NOW, LATER, 3).build()).isEqualTo(new Query(
                "INSERT INTO password_resets (token_hash, user_id, expires_at)\n"
                        + "SELECT :tokenHash, :userId, :expiresAt\n"
                        + "WHERE (SELECT count(*) FROM password_resets WHERE user_id = :userId AND expires_at > :now)"
                        + " < :limit\n",
                Map.of("tokenHash", HASH, "userId", 7L, "now", NOW_UTC, "expiresAt", LATER_UTC, "limit", 3)));
    }

    @Test
    void aLinkWorksWhileItIsUnusedAndNotExpired() {
        Map<String, Object> params = Map.of("tokenHash", HASH, "now", NOW_UTC);
        assertThat(new FindPasswordResetUserQuery(HASH, NOW).build()).isEqualTo(new Query(
                "SELECT user_id FROM password_resets WHERE token_hash = :tokenHash AND NOT used AND expires_at > :now",
                params));
        assertThat(new UsePasswordResetQuery(HASH, NOW).build()).isEqualTo(new Query(
                "UPDATE password_resets SET used = true WHERE token_hash = :tokenHash AND NOT used"
                        + " AND expires_at > :now",
                params));
    }

    @Test
    void theLinksOfAUserAreStoppedAndExpiredOnesDeleted() {
        assertThat(new UseUserPasswordResetsQuery(7).build()).isEqualTo(new Query(
                "UPDATE password_resets SET used = true WHERE user_id = :userId", Map.of("userId", 7L)));
        assertThat(new DeleteExpiredPasswordResetsQuery(NOW).build()).isEqualTo(new Query(
                "DELETE FROM password_resets WHERE token_hash IN (SELECT token_hash FROM password_resets"
                        + " WHERE expires_at <= :now FOR UPDATE SKIP LOCKED)\n",
                Map.of("now", NOW_UTC)));
    }

    @Test
    void theRequestsOfAnAddressAreCountedUnderItsLock() {
        assertThat(new LockResetAddressQuery("127.0.0.1").build()).isEqualTo(new Query(
                "SELECT pg_advisory_xact_lock(:space, hashtext(:address))",
                Map.of("space", 0x72657365, "address", "127.0.0.1")));
        assertThat(new InsertResetRequestQuery("127.0.0.1", NOW, LATER, 20).build()).isEqualTo(new Query(
                "INSERT INTO password_reset_requests (address, expires_at)\n"
                        + "SELECT :address, :expiresAt\n"
                        + "WHERE (SELECT count(*) FROM password_reset_requests WHERE address = :address"
                        + " AND expires_at > :now) < :limit\n",
                Map.of("address", "127.0.0.1", "now", NOW_UTC, "expiresAt", LATER_UTC, "limit", 20)));
        assertThat(new DeleteExpiredResetRequestsQuery(NOW).build()).isEqualTo(new Query(
                "DELETE FROM password_reset_requests WHERE id IN (SELECT id FROM password_reset_requests"
                        + " WHERE expires_at <= :now FOR UPDATE SKIP LOCKED)\n",
                Map.of("now", NOW_UTC)));
    }
}
