package app.loadtest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import app.reminders.FakePushService;
import app.reminders.TestPostgres;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class TestUsersTest {
    private static long count(Connection db, String sql) throws SQLException {
        try (var statement = db.createStatement(); var rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    @Test
    void fillsOneOfEachPerUserReplacesItsOwnAndLeavesADatabaseWithOtherUsersAlone() throws Exception {
        try (EmbeddedPostgres postgres = TestPostgres.start(null);
                Connection db = postgres.getPostgresDatabase().getConnection()) {
            TestUsers.requireNoOthers(db); // no tables yet
            Flyway.configure().dataSource(postgres.getPostgresDatabase()).load().migrate();
            var due = Instant.now().plusSeconds(3600).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);

            TestUsers.fill(db, FakePushService.shared(), 3, due);
            var phones = TestUsers.fill(db, FakePushService.shared(), 2, due);

            assertEquals(2, phones.size());
            TestUsers.requireNoOthers(db); // its own users are no reason to refuse
            assertEquals(2, count(db, "SELECT count(*) FROM users WHERE email LIKE '%@load.example.test'"));
            assertEquals(2, count(db, """
                    SELECT count(*) FROM users u
                    JOIN spring_session s ON s.principal_name = u.id::text
                    JOIN phones p ON p.session_primary_id = s.primary_id
                    JOIN reminders r ON r.user_id = u.id"""));
            assertEquals(1, count(db, "SELECT count(DISTINCT due_at) FROM reminders"));
            assertEquals(2, count(db, "SELECT count(*) FROM spring_session"));

            db.createStatement().execute("INSERT INTO users (email, password_hash) VALUES ('ani@example.test', 'x')");
            assertThrows(IllegalStateException.class, () -> TestUsers.requireNoOthers(db));
            assertThrows(IllegalStateException.class, () -> TestUsers.fill(db, FakePushService.shared(), 1, due));
            assertEquals(3, count(db, "SELECT count(*) FROM users"));
        }
    }
}
