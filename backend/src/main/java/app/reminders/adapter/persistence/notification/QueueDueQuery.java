package app.reminders.adapter.persistence.notification;

import static app.reminders.adapter.persistence.table.DeliveryTable.*;

import app.reminders.adapter.persistence.Query;
import app.reminders.adapter.persistence.table.PhoneTable;
import app.reminders.adapter.persistence.table.ReminderTable;
import app.reminders.adapter.persistence.table.SessionTable;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

/**
 * One statement: writes the deliveries and marks the moment handled. Reminders locked here are skipped by another
 * sender. The sessions are locked, so that one that ends meanwhile does not fail the foreign key.
 */
record QueueDueQuery(Instant now, int limit) {
    Query build() {
        String sql = """
                WITH due AS MATERIALIZED (
                    SELECT %1$s, %2$s, %3$s FROM %4$s
                    WHERE %5$s IS DISTINCT FROM %3$s AND %3$s <= :now
                    ORDER BY %3$s LIMIT :limit FOR UPDATE SKIP LOCKED),
                handled AS (
                    UPDATE %4$s r SET %5$s = due.%3$s FROM due WHERE r.%1$s = due.%1$s),
                targets AS MATERIALIZED (
                    SELECT due.%1$s, due.%3$s, p.%10$s, regexp_replace(lower(split_part(p.%11$s, '/', 3)), ':443$', '')
                    FROM due
                    JOIN %13$s s ON s.%14$s = due.%2$s::text AND s.%15$s > :nowMillis
                    JOIN %12$s p ON p.%10$s = s.%16$s
                    FOR KEY SHARE OF s),
                queued AS (
                    INSERT INTO %6$s (%7$s, %8$s, %9$s)
                    SELECT *, :now FROM targets
                    ON CONFLICT DO NOTHING)
                SELECT count(*) FROM due"""
                .formatted(ReminderTable.ID, ReminderTable.USER_ID, ReminderTable.DUE_AT, ReminderTable.TABLE,
                        ReminderTable.HANDLED_DUE_AT, TABLE, KEY, HOST, NEXT_ATTEMPT_AT, PhoneTable.SESSION,
                        PhoneTable.ENDPOINT, PhoneTable.TABLE, SessionTable.TABLE, SessionTable.USER, SessionTable.EXPIRY,
                        SessionTable.KEY);
        return new Query(
                sql, Map.of("now", now.atOffset(ZoneOffset.UTC), "nowMillis", now.toEpochMilli(), "limit", limit));
    }
}
