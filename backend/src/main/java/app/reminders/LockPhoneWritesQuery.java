package app.reminders;

import java.util.Map;

/** Held to the end of the transaction. */
record LockPhoneWritesQuery() {
    /** Any number that no other advisory lock of this database uses. */
    private static final long LOCK = 0x70686f6e65L; // "phone"

    Query build() {
        return new Query("SELECT pg_advisory_xact_lock(:key)", Map.of("key", LOCK));
    }
}
