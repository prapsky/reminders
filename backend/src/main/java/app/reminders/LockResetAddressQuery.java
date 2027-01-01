package app.reminders;

import java.util.Map;

/**
 * Held to the end of the transaction, so that requests from one address are counted one after the other. Locks with
 * two keys are apart from those with one, such as {@link LockPhoneWritesQuery}.
 */
record LockResetAddressQuery(String address) {
    /** Any number that no other two-key advisory lock of this database uses. */
    private static final int SPACE = 0x72657365; // "rese"

    Query build() {
        return new Query(
                "SELECT pg_advisory_xact_lock(:space, hashtext(:address))",
                Map.of("space", SPACE, "address", address));
    }
}
