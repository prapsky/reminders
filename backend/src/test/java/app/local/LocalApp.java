package app.local;

import app.reminders.RemindersApplication;
import app.reminders.TestMail;
import app.reminders.TestPostgres;
import app.reminders.TestPushKeys;
import java.nio.file.Path;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The local start: {@code ./mvnw spring-boot:test-run}. Needs only Java; the data stays in backend/.localdb,
 * the push key pair and
 * the mails too. Mail goes to a catcher in this process and no further.
 *
 * <p>The annotation is how spring-boot:test-run picks this main class over the scenario runner's. The package is
 * outside app.reminders so that neither the tests nor the application ever scan it.
 */
@SpringBootApplication
public class LocalApp {
    public static void main(String[] args) {
        Path data = Path.of(".localdb");
        TestPostgres.start(data);
        // after the database: it is only made in an empty folder
        TestPostgres.usePushKeys(TestPushKeys.keptIn(data.resolve("push-keys.properties")));
        // that sets a placeholder contact; a real one, which a real iPhone needs, comes from the shell
        if (System.getenv("REMINDERS_PUSH_SUBJECT") != null) {
            System.clearProperty("reminders.push.subject");
        }
        TestMail.useSettings(TestMail.start(data.resolve("mail")).port());
        // another port than 8080 is named in the shell, as the contact above
        if (System.getenv("REMINDERS_SITE_URL") != null) {
            System.clearProperty("reminders.site.url");
        }
        RemindersApplication.main(args);
    }
}
