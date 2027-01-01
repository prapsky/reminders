package app.reminders;

import static app.reminders.DeliveryTable.*;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/**
 * Takes up to {@code limit} deliveries that are ready, oldest first, leaving out the busy hosts: counts the attempt
 * and moves each out of reach until {@code until}. What to send is looked up just before sending.
 */
record ClaimDeliveriesQuery(Instant now, Instant until, int limit, List<String> busyHosts) {
    Query build() {
        String sql = """
                WITH ready AS MATERIALIZED (
                    SELECT %1$s FROM %2$s
                    WHERE %3$s <= :now AND NOT (%4$s = ANY(:busy))
                    ORDER BY %3$s LIMIT :limit FOR UPDATE SKIP LOCKED)
                UPDATE %2$s d SET %3$s = :until, %5$s = d.%5$s + 1 FROM ready
                WHERE (d.%6$s, d.%7$s, d.%8$s) = (ready.%6$s, ready.%7$s, ready.%8$s)
                RETURNING d.%6$s, d.%7$s, d.%8$s, d.%4$s, d.%5$s"""
                .formatted(KEY, TABLE, NEXT_ATTEMPT_AT, HOST, ATTEMPTS, REMINDER, DUE_AT, SESSION);
        return new Query(
                sql,
                Map.of("now", now.atOffset(ZoneOffset.UTC), "until", until.atOffset(ZoneOffset.UTC), "limit", limit,
                        "busy", busyHosts.toArray(String[]::new)));
    }
}
