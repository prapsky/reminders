package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.support.TestPostgres;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

class RestartTest {
    @TempDir
    Path data;

    @Test
    void dataIsStillThereAfterARestart() throws Exception {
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
