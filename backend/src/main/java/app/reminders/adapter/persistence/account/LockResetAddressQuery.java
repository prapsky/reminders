package app.reminders.adapter.persistence.account;

import app.reminders.adapter.persistence.Query;
import app.reminders.adapter.persistence.notification.LockPhoneWritesQuery;
import java.util.Map;

/** Two-key advisory locks are apart from one-key ones such as {@link LockPhoneWritesQuery}. */
record LockResetAddressQuery(String address) {
    /** No other two-key advisory lock of this database may use this number. */
    private static final int SPACE = 0x72657365;

    Query build() {
        return new Query(
                "SELECT pg_advisory_xact_lock(:space, hashtext(:address))",
                Map.of("space", SPACE, "address", address));
    }
}
