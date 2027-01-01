package app.reminders;

import static app.reminders.ResetRequestTable.*;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

/** No row at {@code limit}. Run under the lock on the address, or concurrent requests pass the limit. */
record InsertResetRequestQuery(String address, Instant now, Instant expiresAt, int limit) {
    Query build() {
        String sql = """
                INSERT INTO %1$s (%2$s, %3$s)
                SELECT :address, :expiresAt
                WHERE (SELECT count(*) FROM %1$s WHERE %2$s = :address AND %3$s > :now) < :limit
                """.formatted(TABLE, ADDRESS, EXPIRES_AT);
        return new Query(sql, Map.of("address", address, "limit", limit,
                "now", now.atOffset(ZoneOffset.UTC), "expiresAt", expiresAt.atOffset(ZoneOffset.UTC)));
    }
}
