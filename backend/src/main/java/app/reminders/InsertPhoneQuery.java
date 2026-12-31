package app.reminders;

import static app.reminders.PhoneTable.*;

import java.util.Map;

record InsertPhoneQuery(String session, PushSubscription phone) {
    Query build() {
        String sql = "INSERT INTO %s (%s, %s, %s, %s) VALUES (:session, :endpoint, :p256dh, :auth)"
                .formatted(TABLE, SESSION, ENDPOINT, P256DH, AUTH);
        return new Query(
                sql,
                Map.of("session", session, "endpoint", phone.endpoint(), "p256dh", phone.p256dh(),
                        "auth", phone.auth()));
    }
}
