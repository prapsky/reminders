package app.reminders;

import static app.reminders.PasswordResetTable.*;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

/** Uses up a link that still works. One statement: of two requests at the same moment, one hits the row. */
record UsePasswordResetQuery(byte[] tokenHash, Instant now) {
    Query build() {
        String sql = "UPDATE %1$s SET %2$s = true WHERE %3$s = :tokenHash AND NOT %2$s AND %4$s > :now"
                .formatted(TABLE, USED, TOKEN_HASH, EXPIRES_AT);
        return new Query(sql, Map.of("tokenHash", tokenHash, "now", now.atOffset(ZoneOffset.UTC)));
    }
}
