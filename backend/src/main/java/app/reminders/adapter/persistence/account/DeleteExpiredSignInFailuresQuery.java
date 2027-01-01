package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.SignInFailureTable.*;

import app.reminders.adapter.persistence.Query;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

/** Skips rows another request holds, so that the clean-up never waits and cannot deadlock. */
record DeleteExpiredSignInFailuresQuery(Instant now) {
    Query build() {
        String sql = """
                DELETE FROM %1$s WHERE (%2$s, %3$s) IN
                    (SELECT %2$s, %3$s FROM %1$s WHERE %4$s <= :now FOR UPDATE SKIP LOCKED)
                """.formatted(TABLE, ADDRESS, EMAIL, EXPIRES_AT);
        return new Query(sql, Map.of("now", now.atOffset(ZoneOffset.UTC)));
    }
}
