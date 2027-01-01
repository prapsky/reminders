package app.reminders.adapter.persistence.notification;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.domain.notification.Delivery;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DeliveryQueryTest {
    private static final Instant NOW = Instant.parse("2027-03-10T09:00:00Z");
    private static final Delivery DELIVERY =
            new Delivery(7, NOW, "key", "push.example", 2);

    @Test
    void queueDue() {
        var query = new QueueDueQuery(NOW, 1000).build();

        assertThat(query.sql()).isEqualTo("""
                WITH due AS MATERIALIZED (
                    SELECT id, user_id, due_at FROM reminders
                    WHERE handled_due_at IS DISTINCT FROM due_at AND due_at <= :now
                    ORDER BY due_at LIMIT :limit FOR UPDATE SKIP LOCKED),
                handled AS (
                    UPDATE reminders r SET handled_due_at = due.due_at FROM due WHERE r.id = due.id),
                targets AS MATERIALIZED (
                    SELECT due.id, due.due_at, p.session_primary_id, regexp_replace(lower(split_part(p.endpoint, '/', 3)), ':443$', '')
                    FROM due
                    JOIN spring_session s ON s.principal_name = due.user_id::text AND s.expiry_time > :nowMillis
                    JOIN phones p ON p.session_primary_id = s.primary_id
                    FOR KEY SHARE OF s),
                queued AS (
                    INSERT INTO deliveries (reminder_id, due_at, session_primary_id, host, next_attempt_at)
                    SELECT *, :now FROM targets
                    ON CONFLICT DO NOTHING)
                SELECT count(*) FROM due""");
        assertThat(query.params()).isEqualTo(
                Map.of("now", NOW.atOffset(ZoneOffset.UTC), "nowMillis", NOW.toEpochMilli(), "limit", 1000));
    }

    @Test
    void claim() {
        var query = new ClaimDeliveriesQuery(NOW, NOW.plusSeconds(30), 25, List.of("busy.example")).build();

        assertThat(query.sql()).isEqualTo("""
                WITH ready AS MATERIALIZED (
                    SELECT reminder_id, due_at, session_primary_id FROM deliveries
                    WHERE next_attempt_at <= :now AND NOT (host = ANY(:busy))
                    ORDER BY next_attempt_at LIMIT :limit FOR UPDATE SKIP LOCKED)
                UPDATE deliveries d SET next_attempt_at = :until, attempts = d.attempts + 1 FROM ready
                WHERE (d.reminder_id, d.due_at, d.session_primary_id) = (ready.reminder_id, ready.due_at, ready.session_primary_id)
                RETURNING d.reminder_id, d.due_at, d.session_primary_id, d.host, d.attempts""");
        assertThat(query.params()).containsOnlyKeys("now", "until", "limit", "busy")
                .containsEntry("until", NOW.plusSeconds(30).atOffset(ZoneOffset.UTC)).containsEntry("limit", 25);
        assertThat((String[]) query.params().get("busy")).containsExactly("busy.example");
    }

    @Test
    void findNotification() {
        var query = new FindNotificationQuery(DELIVERY, NOW.plusSeconds(5)).build();

        assertThat(query.sql()).isEqualTo("""
                SELECT r.title, r.description, p.endpoint, p.p256dh, p.auth
                FROM reminders r
                JOIN phones p ON p.session_primary_id = :session
                JOIN spring_session s ON s.primary_id = p.session_primary_id AND s.expiry_time > :nowMillis
                WHERE r.id = :reminder AND r.due_at = :dueAt""");
        assertThat(query.params()).isEqualTo(Map.of("reminder", 7L, "dueAt", NOW.atOffset(ZoneOffset.UTC),
                "session", "key", "nowMillis", NOW.plusSeconds(5).toEpochMilli()));
    }

    @Test
    void deleteAndRetry() {
        var delete = new DeleteDeliveryQuery(DELIVERY).build();
        var retry = new RetryDeliveryQuery(DELIVERY, NOW.plusSeconds(10)).build();

        assertThat(delete.sql()).isEqualTo(
                "DELETE FROM deliveries WHERE reminder_id = :reminder AND due_at = :dueAt AND session_primary_id = :session");
        assertThat(delete.params()).isEqualTo(
                Map.of("reminder", 7L, "dueAt", NOW.atOffset(ZoneOffset.UTC), "session", "key"));
        assertThat(retry.sql()).isEqualTo("UPDATE deliveries SET next_attempt_at = :at WHERE reminder_id = :reminder "
                + "AND due_at = :dueAt AND session_primary_id = :session AND attempts = :attempts");
        assertThat(retry.params()).isEqualTo(Map.of("at", NOW.plusSeconds(10).atOffset(ZoneOffset.UTC),
                "reminder", 7L, "dueAt", NOW.atOffset(ZoneOffset.UTC), "session", "key", "attempts", 2));
    }

    @Test
    void deleteGonePhone() {
        var query = new DeleteGonePhoneQuery("key", "https://push.example/x").build();

        assertThat(query.sql())
                .isEqualTo("DELETE FROM phones WHERE session_primary_id = :session AND endpoint = :endpoint");
        assertThat(query.params()).isEqualTo(Map.of("session", "key", "endpoint", "https://push.example/x"));
    }
}
