package app.local;

import app.reminders.RemindersApplication;
import app.reminders.TestPostgres;
import java.nio.file.Path;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The local start: {@code ./mvnw spring-boot:test-run}. Needs only Java; the data stays in backend/.localdb.
 *
 * <p>The annotation is how spring-boot:test-run picks this main class over the scenario runner's. The package is
 * outside app.reminders so that neither the tests nor the application ever scan it.
 */
@SpringBootApplication
public class LocalApp {
    public static void main(String[] args) {
        TestPostgres.start(Path.of(".localdb"));
        RemindersApplication.main(args);
    }
}
