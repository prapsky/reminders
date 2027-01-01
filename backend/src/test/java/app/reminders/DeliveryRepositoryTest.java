package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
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

    /** 30,000 rows, of which a handful are due: both lookups go by their index, not through the table. */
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

    private String plan(Query query) {
        return String.join("\n", db.sql("EXPLAIN " + query.sql()).params(query.params()).query(String.class).list());
    }
}
