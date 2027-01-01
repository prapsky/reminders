package app.loadtest;

import app.reminders.FakePushService;
import app.reminders.TestPostgres;
import app.reminders.TestPushKeys;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLSocket;
import org.slf4j.LoggerFactory;

/**
 * The application's jar runs in a process of its own, with its own schedule and clock; this one holds the database and
 * the fake push service, fills the first and counts what reaches the second. Run in backend/ of a built copy.
 *
 * <p>The database is a new one, thrown away at the end. LOAD_TEST_DATABASE_URL (with _USERNAME and _PASSWORD) names
 * another one on this computer.
 */
public final class LoadTest {
    /** From the filling to the due moment: the reminders must be in the database before they are due. */
    private static final Duration LEAD = Duration.ofSeconds(20);
    /** How long after the due moment it stops waiting; longer than the limit, to show by how much it was missed. */
    private static final Duration GIVE_UP = Duration.ofSeconds(180);
    private static final String PASSWORD = "changeit"; // of the file that holds the fake's public certificate

    public static void main(String[] args) {
        // the database library tells every line of PostgreSQL's start; the result would be lost among them
        ((Logger) LoggerFactory.getLogger("io.zonky")).setLevel(Level.WARN);
        try {
            System.exit(run(Integer.parseInt(args[0])) ? 0 : 1);
        } catch (IllegalArgumentException | IllegalStateException e) {
            System.out.println(e.getMessage());
            System.exit(1);
        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }
    }

    private static boolean run(int count) throws Exception {
        int replyMillis = Integer.parseInt(setting("LOAD_TEST_REPLY_MS", "200"));
        var url = System.getenv("LOAD_TEST_DATABASE_URL");
        var user = setting("LOAD_TEST_DATABASE_USERNAME", "postgres");
        var password = setting("LOAD_TEST_DATABASE_PASSWORD", "");
        EmbeddedPostgres own = null;
        if (url == null) {
            own = TestPostgres.start(null);
            url = "jdbc:postgresql://localhost:" + own.getPort() + "/postgres";
            user = "postgres";
            password = "";
        }
        try {
            LocalDatabase.require(url); // before the first connection
            try (var db = DriverManager.getConnection(url, user, password)) {
                TestUsers.requireNoOthers(db); // before the application, which writes at its start
                var push = FakePushService.shared();
                var log = Path.of("target", "load-test-application.log").toAbsolutePath();
                var application = start(push, Map.of("SPRING_DATASOURCE_URL", url,
                        "SPRING_DATASOURCE_USERNAME", user, "SPRING_DATASOURCE_PASSWORD", password), log);
                var stop = new Thread(application::destroy); // also on Ctrl+C
                Runtime.getRuntime().addShutdownHook(stop);
                try {
                    awaitStart(application, log);
                    return measure(db, push, application, count, replyMillis, log);
                } finally {
                    application.destroy();
                    if (!application.waitFor(20, TimeUnit.SECONDS)) {
                        application.destroyForcibly().waitFor();
                    }
                }
            }
        } finally {
            if (own != null) {
                own.close();
            }
        }
    }

    private static boolean measure(Connection db, FakePushService push, Process application, int count,
            int replyMillis, Path log) throws SQLException, InterruptedException {
        var due = Instant.now().plus(LEAD).truncatedTo(ChronoUnit.SECONDS);
        var phones = TestUsers.fill(db, push, count, due);
        var arrivals = new ArrayList<List<Instant>>(count);
        for (var phone : phones) {
            var times = Collections.synchronizedList(new ArrayList<Instant>());
            arrivals.add(times);
            phone.meanwhile(message -> {
                times.add(Instant.now());
                pause(replyMillis); // the sender waits for the answer meanwhile
            });
        }
        if (!Instant.now().isBefore(due)) {
            throw new IllegalStateException("Filling the database took longer than " + LEAD.toSeconds() + " s");
        }
        System.out.printf("%d phones, one reminder each, due at %s; the push service answers after %d ms; load %.1f%n",
                count, due, replyMillis, load());
        int waiting;
        do {
            Thread.sleep(1000);
            waiting = waiting(db);
        } while ((waiting > 0 || Instant.now().isBefore(due)) && application.isAlive()
                && Instant.now().isBefore(due.plus(GIVE_UP)));
        Thread.sleep(2000); // for a copy that is still on its way
        var tally = Tally.of(due, arrivals.stream().map(times -> List.copyOf(times)).toList(), waiting);
        print(tally);
        if (!tally.passed()) {
            System.out.println("The application's log: " + log);
        }
        return tally.passed();
    }

    /** Reminders not yet taken and notifications not yet answered for. */
    private static int waiting(Connection db) throws SQLException {
        try (var statement = db.createStatement(); var rows = statement.executeQuery("""
                SELECT (SELECT count(*) FROM reminders WHERE handled_due_at IS DISTINCT FROM due_at)
                     + (SELECT count(*) FROM deliveries)""")) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static void print(Tally t) {
        System.out.printf("""
                messages arrived        %d
                phones reached          %d of %d
                phones reached twice+   %d
                phones missed           %d
                first after due         %s
                last after due          %s (limit %d s)
                still to send at stop   %d
                load at the end         %.1f
                %s
                """, t.messages(), t.reached(), t.phones(), t.more(), t.missing(), seconds(t.firstMillis()),
                seconds(t.lastMillis()), Tally.LIMIT.toSeconds(), t.waiting(), load(), t.passed() ? "PASS" : "FAIL");
    }

    private static String seconds(Long millis) {
        return millis == null ? "-" : "%.1f s".formatted(millis / 1000.0);
    }

    private static double load() {
        return ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage();
    }

    private static String setting(String name, String otherwise) {
        var value = System.getenv(name);
        return value == null ? otherwise : value;
    }

    private static void pause(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** The jar, with nothing from this shell but what it needs to run, so no setting there points it elsewhere. */
    private static Process start(FakePushService push, Map<String, String> database, Path log)
            throws IOException, GeneralSecurityException {
        Path jar;
        try (var files = Files.newDirectoryStream(Path.of("target"), "reminders-*.jar")) {
            jar = files.iterator().next().toAbsolutePath();
        }
        var folder = Files.createDirectories(Path.of("target", "load-test-run")).toAbsolutePath();
        var keys = TestPushKeys.generate();
        var command = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Djavax.net.ssl.trustStore=" + trust(push, folder.resolve("fake-push.p12")),
                "-Djavax.net.ssl.trustStorePassword=" + PASSWORD, "-jar", jar.toString())
                .directory(folder.toFile())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile());
        var environment = command.environment();
        environment.keySet().retainAll(List.of("PATH", "HOME", "TMPDIR", "LANG"));
        environment.putAll(database);
        environment.putAll(Map.of(
                "SERVER_PORT", "0",
                "REMINDERS_PUSH_PUBLIC_KEY", keys.publicKey(),
                "REMINDERS_PUSH_PRIVATE_KEY", keys.privateKey(),
                "REMINDERS_PUSH_SUBJECT", "mailto:reminders@example.com",
                "REMINDERS_PUSH_ALLOWED_HOSTS", push.host(),
                // required at the start; no mail is sent here
                "REMINDERS_MAIL_HOST", "localhost",
                "REMINDERS_MAIL_PORT", "1",
                "REMINDERS_MAIL_FROM", "reminders@example.com",
                "REMINDERS_SITE_URL", "http://localhost:8080"));
        return command.start();
    }

    /** A trust store holding the certificate the fake shows, for the application's process. */
    private static Path trust(FakePushService push, Path file) throws IOException, GeneralSecurityException {
        var address = URI.create("https://" + push.host());
        try (var socket = (SSLSocket) push.client().sslContext().getSocketFactory()
                .createSocket(address.getHost(), address.getPort())) {
            var store = KeyStore.getInstance("PKCS12");
            store.load(null, null);
            store.setCertificateEntry("fake-push", socket.getSession().getPeerCertificates()[0]);
            try (var out = Files.newOutputStream(file)) {
                store.store(out, PASSWORD.toCharArray());
            }
        }
        return file;
    }

    private static void awaitStart(Process application, Path log) throws IOException, InterruptedException {
        var deadline = Instant.now().plusSeconds(90);
        while (!Files.readString(log).contains("Started RemindersApplication")) {
            if (!application.isAlive() || Instant.now().isAfter(deadline)) {
                throw new IllegalStateException("The application did not start. Its log: " + log);
            }
            Thread.sleep(500);
        }
    }
}
