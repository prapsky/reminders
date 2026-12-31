package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The local start keeps its data: the README promises that a restart does not start empty. */
class RestartTest {
    @TempDir
    Path data;

    @Test
    void dataIsStillThereAfterARestart() throws Exception {
        // start() points the application at its database; the other tests need theirs back
        var settings = (Properties) System.getProperties().clone();
        try {
            try (var postgres = TestPostgres.start(data)) {
                var db = JdbcClient.create(postgres.getPostgresDatabase());
                db.sql("CREATE TABLE kept (word text)").update();
                db.sql("INSERT INTO kept VALUES ('still here')").update();
            }
            try (var postgres = TestPostgres.start(data)) {
                var db = JdbcClient.create(postgres.getPostgresDatabase());
                assertThat(db.sql("SELECT word FROM kept").query(String.class).single()).isEqualTo("still here");
            }
        } finally {
            System.setProperties(settings);
        }
    }
}
