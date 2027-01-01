package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Migrations on a database that holds rows already, in a schema of its own. */
class MigrationTest {
    private static final String SCHEMA = "upgrade_check";

    private static Flyway upTo(String target) {
        return Flyway.configure()
                .dataSource(System.getProperty("spring.datasource.url"),
                        System.getProperty("spring.datasource.username"), "")
                .schemas(SCHEMA)
                .target(target)
                .load();
    }

    @Test
    void addingRequestIdsLeavesTheRemindersThereAsTheyAre() {
        var db = JdbcClient.create(new DriverManagerDataSource(System.getProperty("spring.datasource.url"),
                System.getProperty("spring.datasource.username"), ""));
        db.sql("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE").update();
        try {
            upTo("8").migrate();
            db.sql("INSERT INTO upgrade_check.users (email, password_hash) VALUES ('a@example.com', 'x')").update();
            db.sql("""
                    INSERT INTO upgrade_check.reminders (user_id, title, description, due_at)
                    VALUES (1, 'one', 'd', '2027-01-11T02:00:00Z'), (1, 'two', NULL, '2027-01-11T02:00:00Z')""")
                    .update();
            String rows = "SELECT (to_jsonb(r) - 'request_id')::text FROM upgrade_check.reminders r ORDER BY id";
            var before = db.sql(rows).query(String.class).list();

            upTo("9").migrate();

            assertThat(before).hasSize(2);
            assertThat(db.sql(rows).query(String.class).list()).isEqualTo(before);
            assertThat(db.sql("SELECT count(*) FROM upgrade_check.reminders WHERE request_id IS NULL")
                    .query(Integer.class).single()).isEqualTo(2);
        } finally {
            db.sql("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE").update();
        }
    }
}
