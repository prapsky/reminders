package app.reminders;

import java.util.Map;

/** Every statement for the phones table, without a database. */
final class PhoneQueries {
    static final String TABLE = "phones";
    static final String SESSION = "session_primary_id";
    static final String ENDPOINT = "endpoint";
    static final String P256DH = "p256dh";
    static final String AUTH = "auth";

    /** Any number that no other advisory lock of this database uses. */
    private static final long LOCK = 0x70686f6e65L; // "phone"

    /** One statement and its values. */
    record Query(String sql, Map<String, Object> params) {}

    private PhoneQueries() {}

    /** Held to the end of the transaction. */
    static Query lockWrites() {
        return new Query("SELECT pg_advisory_xact_lock(:key)", Map.of("key", LOCK));
    }

    /**
     * The key of the session with this id (Spring Session's own table). FOR KEY SHARE: the session cannot be deleted
     * before the transaction ends.
     */
    static Query holdSession(String sessionId) {
        return new Query(
                "SELECT primary_id FROM spring_session WHERE session_id = :sessionId FOR KEY SHARE",
                Map.of("sessionId", sessionId));
    }

    /** What the new phone replaces: the session's phone, and whoever had the endpoint. */
    static Query delete(String session, String endpoint) {
        return new Query(
                "DELETE FROM " + TABLE + " WHERE " + SESSION + " = :session OR " + ENDPOINT + " = :endpoint",
                Map.of("session", session, "endpoint", endpoint));
    }

    static Query insert(String session, PushSubscription phone) {
        return new Query(
                "INSERT INTO " + TABLE + " (" + String.join(", ", SESSION, ENDPOINT, P256DH, AUTH) + ")"
                        + " VALUES (:session, :endpoint, :p256dh, :auth)",
                Map.of("session", session, "endpoint", phone.endpoint(), "p256dh", phone.p256dh(),
                        "auth", phone.auth()));
    }
}
