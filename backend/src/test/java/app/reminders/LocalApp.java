package app.reminders;

import java.nio.file.Path;

/** The local start: {@code ./mvnw spring-boot:test-run}. Needs only Java; the data stays in backend/.localdb. */
public class LocalApp {
    public static void main(String[] args) {
        TestPostgres.start(Path.of(".localdb"));
        RemindersApplication.main(args);
    }
}
