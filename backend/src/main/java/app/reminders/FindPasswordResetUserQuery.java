package app.reminders;

import static app.reminders.PasswordResetTable.*;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

/** Whose link this is, if it still works. */
record FindPasswordResetUserQuery(byte[] tokenHash, Instant now) {
    Query build() {
        String sql = "SELECT %s FROM %s WHERE %s = :tokenHash AND NOT %s AND %s > :now"
                .formatted(USER_ID, TABLE, TOKEN_HASH, USED, EXPIRES_AT);
        return new Query(sql, Map.of("tokenHash", tokenHash, "now", now.atOffset(ZoneOffset.UTC)));
    }
}
