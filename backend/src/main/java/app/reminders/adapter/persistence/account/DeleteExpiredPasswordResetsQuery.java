package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.PasswordResetTable.*;

import app.reminders.adapter.persistence.Query;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

/** Skips rows another request holds, so that the clean-up never waits and cannot deadlock. */
record DeleteExpiredPasswordResetsQuery(Instant now) {
    Query build() {
        String sql = """
                DELETE FROM %1$s WHERE %2$s IN (SELECT %2$s FROM %1$s WHERE %3$s <= :now FOR UPDATE SKIP LOCKED)
                """.formatted(TABLE, TOKEN_HASH, EXPIRES_AT);
        return new Query(sql, Map.of("now", now.atOffset(ZoneOffset.UTC)));
    }
}
