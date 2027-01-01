package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.PasswordResetTable.*;

import app.reminders.adapter.persistence.Query;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

record UsePasswordResetQuery(byte[] tokenHash, Instant now) {
    Query build() {
        String sql = "UPDATE %1$s SET %2$s = true WHERE %3$s = :tokenHash AND NOT %2$s AND %4$s > :now"
                .formatted(TABLE, USED, TOKEN_HASH, EXPIRES_AT);
        return new Query(sql, Map.of("tokenHash", tokenHash, "now", now.atOffset(ZoneOffset.UTC)));
    }
}
