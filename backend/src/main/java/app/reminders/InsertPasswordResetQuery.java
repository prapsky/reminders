package app.reminders;

import static app.reminders.PasswordResetTable.*;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

/**
 * Stores a link, unless the user has {@code limit} links that have not expired. Under the lock on the user, so that
 * requests at the same moment are counted one after the other.
 */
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
