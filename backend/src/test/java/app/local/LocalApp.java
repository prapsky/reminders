package app.local;

import app.reminders.RemindersApplication;
import app.reminders.support.TestMail;
import app.reminders.support.TestPostgres;
import app.reminders.support.TestPushKeys;
import java.nio.file.Path;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The local start: {@code ./mvnw spring-boot:test-run}. Data stays in backend/.localdb; mail goes no further than this
 * process.
 *
 * <p>The annotation makes spring-boot:test-run pick this main class over the scenario runner's. The package is outside
 * app.reminders so that neither the tests nor the application scan it.
 */
@SpringBootApplication
public class LocalApp {
    public static void main(String[] args) {
        Path data = Path.of(".localdb");
        TestPostgres.start(data);
        // after the database: initdb needs an empty folder
        TestPostgres.usePushKeys(TestPushKeys.keptIn(data.resolve("push-keys.properties")));
        // usePushKeys set a system property, which would win over the shell's variable
        if (System.getenv("REMINDERS_PUSH_SUBJECT") != null) {
            System.clearProperty("reminders.push.subject");
        }
        TestMail.useSettings(TestMail.start(data.resolve("mail")).port());
        if (System.getenv("REMINDERS_SITE_URL") != null) {
            System.clearProperty("reminders.site.url");
        }
        RemindersApplication.main(args);
    }
}
