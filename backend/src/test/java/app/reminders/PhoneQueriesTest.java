package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class PhoneQueriesTest {
    @Test
    void theWritersLockLastsForTheTransaction() {
        assertThat(PhoneQueries.lockWrites()).isEqualTo(new PhoneQueries.Query(
                "SELECT pg_advisory_xact_lock(:key)", Map.of("key", 0x70686f6e65L)));
    }

    @Test
    void theSessionIsFoundByItsIdAndHeld() {
        assertThat(PhoneQueries.holdSession("s-1")).isEqualTo(new PhoneQueries.Query(
                "SELECT primary_id FROM spring_session WHERE session_id = :sessionId FOR KEY SHARE",
                Map.of("sessionId", "s-1")));
    }

    @Test
    void theSessionsPhoneAndTheOwnerOfTheEndpointAreDeleted() {
        assertThat(PhoneQueries.delete("key", "https://a/1")).isEqualTo(new PhoneQueries.Query(
                "DELETE FROM phones WHERE session_primary_id = :session OR endpoint = :endpoint",
                Map.of("session", "key", "endpoint", "https://a/1")));
    }

    @Test
    void aPhoneIsInsertedWithBoundValues() {
        assertThat(PhoneQueries.insert("key", new PushSubscription("https://a/1", "p", "a")))
                .isEqualTo(new PhoneQueries.Query(
                        "INSERT INTO phones (session_primary_id, endpoint, p256dh, auth)"
                                + " VALUES (:session, :endpoint, :p256dh, :auth)",
                        Map.of("session", "key", "endpoint", "https://a/1", "p256dh", "p", "auth", "a")));
    }
}
