package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.PasswordResetTable.*;

import app.reminders.adapter.persistence.Query;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

/** No row at {@code limit} unexpired links. Run under the lock on the user, or concurrent requests pass the limit. */
record InsertPasswordResetQuery(byte[] tokenHash, long userId, Instant now, Instant expiresAt, int limit) {
    Query build() {
        String sql = """
                INSERT INTO %1$s (%2$s, %3$s, %4$s)
                SELECT :tokenHash, :userId, :expiresAt
                WHERE (SELECT count(*) FROM %1$s WHERE %3$s = :userId AND %4$s > :now) < :limit
                """.formatted(TABLE, TOKEN_HASH, USER_ID, EXPIRES_AT);
        return new Query(sql, Map.of("tokenHash", tokenHash, "userId", userId, "limit", limit,
                "now", now.atOffset(ZoneOffset.UTC), "expiresAt", expiresAt.atOffset(ZoneOffset.UTC)));
    }
}
