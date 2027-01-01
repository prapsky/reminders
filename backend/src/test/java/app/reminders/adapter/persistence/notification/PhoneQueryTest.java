package app.reminders.adapter.persistence.notification;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.adapter.persistence.Query;
import app.reminders.domain.notification.PushSubscription;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PhoneQueryTest {
    @Test
    void theWritersLockLastsForTheTransaction() {
        assertThat(new LockPhoneWritesQuery().build()).isEqualTo(new Query(
                "SELECT pg_advisory_xact_lock(:key)", Map.of("key", 0x70686f6e65L)));
    }

    @Test
    void theSessionsPhoneAndTheOwnerOfTheEndpointAreDeleted() {
        assertThat(new DeleteReplacedPhonesQuery("key", "https://a/1").build()).isEqualTo(new Query(
                "DELETE FROM phones WHERE session_primary_id = :session OR endpoint = :endpoint",
                Map.of("session", "key", "endpoint", "https://a/1")));
    }

    @Test
    void aPhoneIsInsertedWithBoundValues() {
        assertThat(new InsertPhoneQuery("key", new PushSubscription("https://a/1", "p", "a")).build())
                .isEqualTo(new Query(
                        "INSERT INTO phones (session_primary_id, endpoint, p256dh, auth)"
                                + " VALUES (:session, :endpoint, :p256dh, :auth)",
                        Map.of("session", "key", "endpoint", "https://a/1", "p256dh", "p", "auth", "a")));
    }
}
