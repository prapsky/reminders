package app.reminders.adapter.persistence.notification;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

public record LockPhoneWritesQuery() {
    /** No other one-key advisory lock of this database may use this number. */
    private static final long LOCK = 0x70686f6e65L;

    Query build() {
        return new Query("SELECT pg_advisory_xact_lock(:key)", Map.of("key", LOCK));
    }
}
