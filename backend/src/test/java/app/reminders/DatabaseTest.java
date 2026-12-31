package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
class DatabaseTest {
    @Autowired
    JdbcClient db;

    @Test
    void theApplicationIsConnectedToItsOwnPostgreSql() {
        assertThat(db.sql("SELECT version()").query(String.class).single()).startsWith("PostgreSQL 18.");
    }

    /** Otherwise the server's own log repeats the values of a refused row, a phone's keys among them. */
    @Test
    void theServerLogsNoRowValues() {
        assertThat(db.sql("SHOW log_error_verbosity").query(String.class).single()).isEqualTo("terse");
    }

    @Test
    void flywayHasRun() {
        assertThat(db.sql("SELECT to_regclass('flyway_schema_history') IS NOT NULL").query(Boolean.class).single())
                .isTrue();
    }

    @Test
    void tablesCanBeEmptiedForTheNextTest() {
        db.sql("CREATE TABLE parent (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY)").update();
        db.sql("CREATE TABLE child (parent_id bigint REFERENCES parent)").update();
        try {
            db.sql("INSERT INTO parent DEFAULT VALUES").update();
            db.sql("INSERT INTO child VALUES (1)").update();

            TestPostgres.emptyTables(db);

            assertThat(db.sql("SELECT count(*) FROM child").query(Long.class).single()).isZero();
            assertThat(db.sql("INSERT INTO parent DEFAULT VALUES RETURNING id").query(Long.class).single())
                    .isEqualTo(1);
            assertThat(db.sql("SELECT to_regclass('flyway_schema_history') IS NOT NULL")
                    .query(Boolean.class).single()).isTrue();
        } finally {
            db.sql("DROP TABLE child, parent").update();
        }
    }
}
