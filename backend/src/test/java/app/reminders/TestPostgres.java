package app.reminders;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;
import org.springframework.jdbc.core.simple.JdbcClient;

/** A real PostgreSQL of our own, for the test run and for the local start. */
public class TestPostgres implements LauncherSessionListener {
    private EmbeddedPostgres postgres;

    @Override
    public void launcherSessionOpened(LauncherSession session) {
        postgres = start(null);
        usePushKeys(TestPushKeys.generate());
        TestMail.useSettings(1); // nothing listens there; a test that reads mail starts its own catcher
        System.setProperty("reminders.sender.enabled", "false"); // tests say when due reminders are sent
    }

    @Override
    public void launcherSessionClosed(LauncherSession session) {
        try {
            postgres.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Like the database settings: system properties, so a pair named in the shell is not used. */
    public static void usePushKeys(TestPushKeys keys) {
        System.setProperty("reminders.push.public-key", keys.publicKey());
        System.setProperty("reminders.push.private-key", keys.privateKey());
        System.setProperty("reminders.push.subject", "mailto:reminders@example.com"); // a placeholder contact
    }

    /** For tests that share the database: every table of the application is empty again, ids start at 1. */
    public static void emptyTables(JdbcClient db) {
        db.sql("""
                DO $$
                DECLARE tables text;
                BEGIN
                    SELECT string_agg(format('%I', tablename), ', ') INTO tables FROM pg_tables
                    WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history';
                    IF tables IS NOT NULL THEN
                        EXECUTE 'TRUNCATE ' || tables || ' RESTART IDENTITY CASCADE';
                    END IF;
                END $$
                """).update();
    }

    /**
     * Starts PostgreSQL and points the application at it. System properties win over environment variables, so
     * neither tests nor the local start can reach a database named in the shell.
     *
     * @param data where the data is kept between starts; null = thrown away at the end
     */
    public static EmbeddedPostgres start(Path data) {
        try {
            // the default 10 seconds is too short on a loaded computer
            // terse: the server's log never repeats the values of a refused row, such as a phone's keys
            var builder = EmbeddedPostgres.builder()
                    .setPGStartupWait(Duration.ofSeconds(60))
                    .setServerConfig("log_error_verbosity", "terse");
            if (data != null) {
                builder.setDataDirectory(data.toAbsolutePath()).setCleanDataDirectory(false);
            }
            var postgres = builder.start();
            System.setProperty("spring.datasource.url", postgres.getJdbcUrl("postgres", "postgres"));
            System.setProperty("spring.datasource.username", "postgres");
            System.setProperty("spring.datasource.password", "");
            return postgres;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
