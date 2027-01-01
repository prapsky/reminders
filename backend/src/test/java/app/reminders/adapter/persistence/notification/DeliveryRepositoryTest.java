package app.reminders.adapter.persistence.notification;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.adapter.persistence.Query;
import app.reminders.application.notification.DeliveryRepository;
import app.reminders.domain.notification.Delivery;
import app.reminders.domain.notification.Notification;
import app.reminders.domain.notification.PushSubscription;
import app.reminders.support.TestPostgres;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
class DeliveryRepositoryTest {
    private static final Instant NOW = Instant.parse("2027-03-10T09:00:00Z");

    @Autowired
    JdbcClient db;

    @Autowired
    DeliveryRepository deliveries;

    @BeforeEach
    void emptyTables() {
        TestPostgres.emptyTables(db);
    }

    @Test
    void whatIsDueIsFoundByItsIndex() {
        db.sql("INSERT INTO users (email, password_hash) VALUES ('a@example.com', 'x')").update();
        db.sql("""
                INSERT INTO reminders (user_id, title, due_at, handled_due_at)
                SELECT 1, 't', t, t FROM (SELECT timestamptz '2027-01-01' + i * interval '1 minute' AS t
                                          FROM generate_series(1, 30000) i) past""").update();
        db.sql("INSERT INTO spring_session VALUES ('key', 'id', 0, 0, 100, 9999999999999, '1')").update();
        db.sql("""
                INSERT INTO deliveries (reminder_id, due_at, session_primary_id, host, next_attempt_at)
                SELECT id, due_at, 'key', 'h', timestamptz '2028-01-01' FROM reminders""").update();
        db.sql("ANALYZE").update();

        assertThat(plan(new QueueDueQuery(NOW, 1000).build())).contains("reminders_unhandled_due_idx");
        assertThat(plan(new ClaimDeliveriesQuery(NOW, NOW, 25, List.of()).build()))
                .contains("deliveries_next_attempt_idx")
                .doesNotContain("Seq Scan on deliveries");
    }

    @Test
    void aNotificationIsFoundOnlyWhileTheDeliveryHolds() {
        db.sql("INSERT INTO users (email, password_hash) VALUES ('a@example.com', 'x')").update();
        db.sql("INSERT INTO reminders (user_id, title, due_at) VALUES (1, 't', :due)")
                .param("due", NOW.atOffset(ZoneOffset.UTC)).update();
        db.sql("INSERT INTO spring_session VALUES ('key', 'id', 0, 0, 100, :expires, '1')")
                .param("expires", NOW.toEpochMilli() + 1).update();
        var delivery = new Delivery(1, NOW, "key", "h", 1);
        assertThat(deliveries.find(delivery, NOW)).isEmpty();

        db.sql("INSERT INTO phones VALUES ('key', 'https://h/1', 'p', 'a')").update();

        assertThat(deliveries.find(delivery, NOW))
                .contains(new Notification("t", null, new PushSubscription("https://h/1", "p", "a")));
        assertThat(deliveries.find(delivery, NOW.plusMillis(1))).isEmpty();
        assertThat(deliveries.find(new Delivery(1, NOW.plusSeconds(1), "key", "h", 1), NOW)).isEmpty();
        assertThat(deliveries.find(new Delivery(2, NOW, "key", "h", 1), NOW)).isEmpty();
    }

    @Test
    void anAddressWithTheDefaultPortIsQueuedUnderTheSameHostAsOneWithout() {
        db.sql("INSERT INTO users (email, password_hash) VALUES ('a@example.com', 'x')").update();
        db.sql("INSERT INTO reminders (user_id, title, due_at) VALUES (1, 't', :due)")
                .param("due", NOW.atOffset(ZoneOffset.UTC)).update();
        var endpoints = List.of("https://push.example/a", "https://Push.Example:443/b", "https://push.example:4433/c");
        for (int i = 0; i < endpoints.size(); i++) {
            db.sql("INSERT INTO spring_session VALUES (:key, :key, 0, 0, 100, 9999999999999, '1')")
                    .param("key", "key" + i).update();
            db.sql("INSERT INTO phones VALUES (:key, :endpoint, 'p', 'a')")
                    .param("key", "key" + i).param("endpoint", endpoints.get(i)).update();
        }

        deliveries.queueDue(NOW, 10);

        assertThat(deliveries.claim(NOW, NOW.plusSeconds(30), 10, List.of()))
                .extracting(Delivery::host)
                .containsExactlyInAnyOrder("push.example", "push.example", "push.example:4433");
    }

    private String plan(Query query) {
        return String.join("\n", db.sql("EXPLAIN " + query.sql()).params(query.params()).query(String.class).list());
    }
}
