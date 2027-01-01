package app.reminders;

import static app.reminders.TestPushKeys.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

/** DELETE /api/account, with real sessions on real PostgreSQL. */
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AccountDeletionTest {
    private static final String P256DH = TestPushKeys.generate().publicKey();
    private static final String AUTH = text(new byte[16]);
    private static final String TOKEN = "3f1c9a52-6f0e-4a4e-9d55-2f4b8f7d0c11";

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    @Autowired
    DeliveryRepository deliveries;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    PasswordResetRepository resets;

    @MockitoSpyBean
    UserRepository users;

    @TestBean
    PasswordEncoder passwords; // many accounts; PasswordCostTest proves the real cost

    static PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(4);
    }

    @BeforeEach
    void emptyTables() {
        TestPostgres.emptyTables(db);
    }

    private HttpResponse<String> signIn(String email, String password) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/session"))
                        .header("Content-Type", "application/json")
                        .header("Cookie", "XSRF-TOKEN=" + TOKEN)
                        .header("X-XSRF-TOKEN", TOKEN)
                        .POST(HttpRequest.BodyPublishers.ofString(
                                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private SignedInClient client(HttpResponse<String> signedIn) {
        String cookie = signedIn.headers().allValues("set-cookie").stream()
                .filter(c -> c.startsWith("SESSION="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no session cookie, status " + signedIn.statusCode()));
        return new SignedInClient(port, cookie.substring(0, cookie.indexOf(';')));
    }

    private static String phone(String name) {
        return "{\"endpoint\":\"https://fcm.googleapis.com/fcm/send/" + name + "\",\"keys\":{\"p256dh\":\"" + P256DH
                + "\",\"auth\":\"" + AUTH + "\"}}";
    }

    private static final String REMINDER =
            "{\"title\":\"Pay rent\",\"date\":\"2099-01-11\",\"time\":\"09:00\",\"timeZone\":\"UTC\"}";

    /** A user with something in every table: two sessions, phones, reminders, waiting sends, a failed sign-in, a link. */
    private SignedInClient userWithEverything(String name) throws Exception {
        String email = name + "@example.com";
        var first = SignedInClient.signUp(port, email);
        var second = client(signIn(email, "abcd1234"));
        assertThat(first.put("/api/phone", phone(name + "-1")).statusCode()).isEqualTo(204);
        assertThat(second.put("/api/phone", phone(name + "-2")).statusCode()).isEqualTo(204);
        assertThat(first.post("/api/reminders", REMINDER).statusCode()).isEqualTo(201);
        db.sql("UPDATE reminders SET due_at = now() WHERE due_at > now()").update(); // the API takes no past time
        deliveries.queueDue(soon(), 1000);
        long id = db.sql("SELECT id FROM users WHERE email = :email").param("email", email).query(Long.class).single();
        assertThat(resets.create(PasswordResetService.hash(name), id, Instant.now(), soon(), 3)).isTrue();
        failToSignIn(name); // after the sign-in above, which forgot the count
        return first;
    }

    /** Every row of every table there is, so that a table added later cannot be forgotten. */
    private Map<String, List<String>> everyRow() {
        var rows = new LinkedHashMap<String, List<String>>();
        // the requests for a reset link are counted by network address only: no row is a user's
        db.sql("SELECT tablename FROM pg_tables WHERE schemaname = 'public' AND tablename NOT IN"
                        + " ('flyway_schema_history', 'password_reset_requests') ORDER BY 1")
                .query(String.class)
                .list()
                .forEach(table -> rows.put(table, db.sql("SELECT t::text FROM " + table + " t"
                                // the count of a whole address (email '') is nobody's
                                + (table.equals("sign_in_failures") ? " WHERE email <> ''" : "") + " ORDER BY 1")
                        .query(String.class)
                        .list()));
        return rows;
    }

    @Test
    void noRowOfTheUserIsLeftInAnyTableAndOthersStay(CapturedOutput output) throws Exception {
        userWithEverything("budi");
        var othersOnly = everyRow();
        var ani = userWithEverything("ani");
        everyRow().forEach((table, rows) -> assertThat(rows.size())
                .as("the test gives the user no row in %s", table)
                .isGreaterThan(othersOnly.get(table).size()));

        var response = ani.delete("/api/account");

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.body()).isEmpty();
        assertThat(everyRow()).isEqualTo(othersOnly);
        assertThat(response.headers().allValues("set-cookie"))
                .anyMatch(c -> c.startsWith("SESSION=;") && c.contains("Max-Age=0"));
        assertThat(output).doesNotContainIgnoringCase("ani@example.com");
    }

    @Test
    void everySessionIsSignedOutAndTheEmailCanSignUpAgain() throws Exception {
        var first = SignedInClient.signUp(port, "ani@example.com");
        var second = client(signIn("ani@example.com", "abcd1234"));
        first.post("/api/reminders", REMINDER);

        assertThat(first.delete("/api/account").statusCode()).isEqualTo(204);

        assertThat(first.get("/api/reminders").statusCode()).isEqualTo(401);
        assertThat(second.get("/api/reminders").statusCode()).isEqualTo(401);
        assertThat(signIn("ani@example.com", "abcd1234").statusCode()).isEqualTo(401);
        var again = SignedInClient.signUp(port, "ani@example.com");
        assertThat(again.get("/api/reminders").body()).startsWith("{\"data\":[],");
    }

    @Test
    void aDeletionThatFailsHalfwayChangesNothing() throws Exception {
        var ani = userWithEverything("ani");
        var before = everyRow();
        doThrow(new IllegalStateException("boom")).when(users).delete(anyLong());

        assertThat(ani.delete("/api/account").statusCode()).isEqualTo(500);

        var after = everyRow();
        assertThat(after.remove("spring_session")).hasSameSizeAs(before.remove("spring_session")); // last visit moved
        assertThat(after).isEqualTo(before);
        assertThat(ani.get("/api/account").statusCode()).isEqualTo(200);
    }

    /** The column keeps whole seconds, so "now" may have been rounded up. */
    private static Instant soon() {
        return Instant.now().plusSeconds(5);
    }

    private void failToSignIn(String name) throws Exception {
        assertThat(signIn(name.toUpperCase() + "@example.com", "wrong-password").statusCode()).isEqualTo(401);
    }

    private interface Call<T> {
        T run() throws Exception;
    }

    /** Runs the call on its own thread and returns once it has ended or is waiting for a lock. */
    private <T> FutureTask<T> startUntilItEndsOrWaits(Call<T> call) throws InterruptedException {
        int waiting = waiting();
        var task = new FutureTask<>(call::run);
        Thread.ofVirtual().start(task);
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (!task.isDone() && waiting() == waiting) {
            assertThat(System.nanoTime()).as("neither ended nor waiting").isLessThan(deadline);
            Thread.sleep(5);
        }
        return task;
    }

    private int waiting() {
        return db.sql("SELECT count(*) FROM pg_locks WHERE NOT granted").query(Integer.class).single();
    }

    /** Holds the rows the query locks, so that whatever needs them stops there while the body runs. */
    private void holding(String lock, Call<?> body) {
        transaction.executeWithoutResult(status -> {
            db.sql(lock).query((rs, row) -> 0).list();
            try {
                body.run();
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

    /** A deletion stops here after the sessions, and before the sign-in failures and the user. */
    private static final String HALFWAY = "SELECT 1 FROM sign_in_failures WHERE email <> '' FOR UPDATE";

    private static <T> T result(Future<T> task) throws Exception {
        return task.get(20, TimeUnit.SECONDS);
    }

    private void assertNothingOfAnyUserIsLeft() {
        everyRow().forEach((table, rows) -> assertThat(rows).as(table).isEmpty());
    }

    /** What the same user does elsewhere while their account is being deleted. */
    @ParameterizedTest
    @CsvSource({"new reminder, 401", "stored phone, 401", "second deletion, 204", "deleted reminder, 404",
        "changed reminder, 404",
        "repeated reminder, 401"})
    void aRequestDuringTheDeletionLeavesNothingAndNoServerError(String what, int status) throws Exception {
        var ani = userWithEverything("ani");
        var other = client(signIn("ani@example.com", "abcd1234"));
        failToSignIn("ani");
        String repeatable = REMINDER.replace("{", "{\"requestId\":\"0f8b6c1e-2d4a-4b7f-9a3e-5c1d2e3f4a5b\",");
        assertThat(other.post("/api/reminders", repeatable).statusCode()).isEqualTo(201);
        var deletion = new ArrayList<Future<HttpResponse<String>>>();

        holding(HALFWAY, () -> {
            deletion.add(startUntilItEndsOrWaits(() -> ani.delete("/api/account")));
            deletion.add(startUntilItEndsOrWaits(() -> switch (what) {
                case "new reminder" -> other.post("/api/reminders", REMINDER);
                case "repeated reminder" -> other.post("/api/reminders", repeatable);
                case "stored phone" -> other.put("/api/phone", phone("ani-3"));
                case "second deletion" -> other.delete("/api/account");
                case "deleted reminder" -> other.delete("/api/reminders/1");
                default -> other.put("/api/reminders/1", REMINDER);
            }));
            return null;
        });

        assertThat(result(deletion.get(0)).statusCode()).isEqualTo(204);
        assertThat(result(deletion.get(1)).statusCode()).isEqualTo(status);
        assertNothingOfAnyUserIsLeft();
    }

    @Test
    void aSignInDuringTheDeletionGivesNoSessionThatWorks() throws Exception {
        var ani = userWithEverything("ani");
        var tasks = new ArrayList<Future<HttpResponse<String>>>();

        // stops the deletion at the cascade of the sessions, before it has reached the sign-in failures
        holding("SELECT 1 FROM deliveries FOR UPDATE", () -> {
            tasks.add(startUntilItEndsOrWaits(() -> ani.delete("/api/account")));
            tasks.add(startUntilItEndsOrWaits(() -> signIn("ani@example.com", "abcd1234")));
            return null;
        });

        assertThat(result(tasks.get(0)).statusCode()).isEqualTo(204);
        var signedIn = result(tasks.get(1));
        assertThat(signedIn.statusCode()).isEqualTo(200); // the password was right when it was looked at
        assertThat(client(signedIn).get("/api/reminders").statusCode()).isEqualTo(401);
        assertNothingOfAnyUserIsLeft();
    }

    @Test
    void theSenderPassesOverAnAccountThatIsBeingDeleted() throws Exception {
        var ani = userWithEverything("ani");
        db.sql("UPDATE reminders SET handled_due_at = NULL").update();
        var deletion = new ArrayList<Future<HttpResponse<String>>>();

        holding(HALFWAY, () -> {
            deletion.add(startUntilItEndsOrWaits(() -> ani.delete("/api/account")));
            var queued = startUntilItEndsOrWaits(() -> deliveries.queueDue(soon(), 1000));
            assertThat(queued.isDone()).as("the sender did not wait").isTrue();
            assertThat(queued.get()).isZero();
            return null;
        });

        assertThat(result(deletion.get(0)).statusCode()).isEqualTo(204);
        assertNothingOfAnyUserIsLeft();
    }

    @Test
    void aDeletionWaitsForTheSenderThatIsQueueing() throws Exception {
        var ani = userWithEverything("ani");
        db.sql("UPDATE reminders SET handled_due_at = NULL").update();
        db.sql("DELETE FROM deliveries").update();
        var deletion = new ArrayList<Future<HttpResponse<String>>>();

        transaction.executeWithoutResult(status -> {
            assertThat(deliveries.queueDue(soon(), 1000)).isEqualTo(1);
            try {
                deletion.add(startUntilItEndsOrWaits(() -> ani.delete("/api/account")));
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        });

        assertThat(result(deletion.get(0)).statusCode()).isEqualTo(204);
        assertNothingOfAnyUserIsLeft();
    }

    /** Signing out on another phone, as the sender meets it: the session goes while its reminders are queued. */
    @Test
    void aSessionThatEndsWhileTheSenderQueuesDoesNotFailTheBatch() throws Exception {
        userWithEverything("ani");
        db.sql("UPDATE reminders SET handled_due_at = NULL").update();
        db.sql("DELETE FROM deliveries").update();
        var queued = new ArrayList<Future<Integer>>();

        transaction.executeWithoutResult(status -> {
            db.sql("DELETE FROM spring_session WHERE primary_id = (SELECT min(session_primary_id) FROM phones)")
                    .update();
            try {
                queued.add(startUntilItEndsOrWaits(() -> deliveries.queueDue(soon(), 1000)));
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        });

        assertThat(result(queued.get(0))).isEqualTo(1);
        assertThat(db.sql("SELECT count(*) FROM deliveries").query(Long.class).single()).isEqualTo(1);
    }
}
