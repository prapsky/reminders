package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.SignInFailureTable.*;

import app.reminders.adapter.persistence.Query;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

/**
 * No row is hit at the limit. The count lasts until {@code until} from its first attempt, and again from the one
 * that reaches the limit. One statement, so that attempts at the same moment queue on the row.
 */
record CountSignInAttemptQuery(String address, String email, int limit, Instant now, Instant until) {
    Query build() {
        String sql = """
                INSERT INTO %1$s AS f (%2$s, %3$s, %4$s, %5$s)
                VALUES (:address, %6$s, 1, :until)
                ON CONFLICT (%2$s, %3$s) DO UPDATE SET
                    %4$s = CASE WHEN f.%5$s <= :now THEN 1 ELSE f.%4$s + 1 END,
                    %5$s = CASE WHEN f.%5$s <= :now OR f.%4$s + 1 = :limit
                                      THEN excluded.%5$s ELSE f.%5$s END
                WHERE f.%5$s <= :now OR f.%4$s < :limit
                """.formatted(TABLE, ADDRESS, EMAIL, FAILURES, EXPIRES_AT, FOLDED_EMAIL);
        return new Query(sql, Map.of("address", address, "email", email, "limit", limit,
                "now", now.atOffset(ZoneOffset.UTC), "until", until.atOffset(ZoneOffset.UTC)));
    }
}
