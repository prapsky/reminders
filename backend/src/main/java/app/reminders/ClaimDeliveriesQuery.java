package app.reminders;

import static app.reminders.DeliveryTable.*;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/**
 * Takes up to {@code limit} deliveries that are ready, oldest first, leaving out the busy hosts: counts the attempt
 * and moves each out of reach until {@code until}. Returns them with what to send and where; a phone or endpoint of
 * null means there is no phone any more, or its session has expired.
 */
record ClaimDeliveriesQuery(Instant now, Instant until, int limit, List<String> busyHosts) {
    Query build() {
        String sql = """
                WITH ready AS MATERIALIZED (
                    SELECT %1$s FROM %2$s
                    WHERE %3$s <= :now AND NOT (%4$s = ANY(:busy))
                    ORDER BY %3$s LIMIT :limit FOR UPDATE SKIP LOCKED),
                claimed AS (
                    UPDATE %2$s d SET %3$s = :until, %5$s = d.%5$s + 1 FROM ready
                    WHERE (d.%6$s, d.%7$s, d.%8$s) = (ready.%6$s, ready.%7$s, ready.%8$s)
                    RETURNING d.*)
                SELECT c.%6$s, c.%7$s, c.%8$s, c.%4$s, c.%5$s, r.%9$s, r.%10$s, p.%11$s, p.%12$s, p.%13$s
                FROM claimed c
                JOIN %14$s r ON r.%15$s = c.%6$s
                JOIN spring_session s ON s.primary_id = c.%8$s
                LEFT JOIN %16$s p ON p.%17$s = c.%8$s AND s.expiry_time > :nowMillis"""
                .formatted(KEY, TABLE, NEXT_ATTEMPT_AT, HOST, ATTEMPTS, REMINDER, DUE_AT, SESSION,
                        ReminderTable.TITLE, ReminderTable.DESCRIPTION, PhoneTable.ENDPOINT, PhoneTable.P256DH,
                        PhoneTable.AUTH, ReminderTable.TABLE, ReminderTable.ID, PhoneTable.TABLE, PhoneTable.SESSION);
        return new Query(
                sql,
                Map.of("now", now.atOffset(ZoneOffset.UTC), "until", until.atOffset(ZoneOffset.UTC),
                        "nowMillis", now.toEpochMilli(), "limit", limit,
                        "busy", busyHosts.toArray(String[]::new)));
    }
}
