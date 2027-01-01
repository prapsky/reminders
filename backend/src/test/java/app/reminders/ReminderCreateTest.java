package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.transaction.support.TransactionTemplate;

/** POST /api/reminders from end to end: real security, real PostgreSQL, a clock that stands still. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReminderCreateTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    @Autowired
    TransactionTemplate transaction;

    @TestBean
    Clock clock;

    @TestBean
    PasswordEncoder passwords; // every case creates an account; PasswordCostTest proves the real cost

    static PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(4);
    }

    static Clock clock() {
        return Clock.fixed(Instant.parse("2027-01-10T01:00:00Z"), ZoneOffset.UTC); // 08:00 in Jakarta
    }

    private SignedInClient ani; // user 1

    @BeforeEach
    void signUp() throws Exception {
        TestPostgres.emptyTables(db);
        ani = SignedInClient.signUp(port, "ani@example.com");
    }

    private static String body(String title, String description, String date, String time, String zone) {
        return "{\"title\":\"" + title + "\",\"description\":" + (description == null ? "null" : "\"" + description + "\"")
                + ",\"date\":\"" + date + "\",\"time\":\"" + time + "\",\"timeZone\":\"" + zone + "\"}";
    }

    private long saved() {
        return db.sql("SELECT count(*) FROM reminders").query(Long.class).single();
    }

    @Test
    void theReminderIsSavedForTheSignedInUserAndListed() throws Exception {
        var response = ani.post("/api/reminders",
                body("  Pay rent ", " Transfer to owner ", "2027-01-11", "09:00", "Asia/Jakarta")
                        .replace("{", "{\"userId\":99,\"id\":99,"));

        String reminder = "{\"id\":1,\"title\":\"Pay rent\",\"description\":\"Transfer to owner\","
                + "\"dueAt\":\"2027-01-11T02:00:00Z\"}";
        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).isEqualTo(reminder);
        assertThat(ani.get("/api/reminders").body()).startsWith("{\"data\":[" + reminder + "]");
        assertThat(db.sql("SELECT user_id FROM reminders").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void everyWrongFieldIsNamedAtOnceAndNothingIsSaved() throws Exception {
        var response = ani.post("/api/reminders",
                body("\u3000", "a".repeat(1001), "2027-02-30", "24:00", "+07:00"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_input\",\"fields\":{\"title\":\"missing\","
                + "\"description\":\"too_long\",\"date\":\"not_valid\",\"time\":\"not_valid\","
                + "\"timeZone\":\"not_valid\"}}");
        assertThat(saved()).isZero();
    }

    /** What Java lets through must pass the database's CHECK too: a refusal there would be a 500. */
    @ParameterizedTest
    @ValueSource(strings = {"\\u00a0", "\\u3000", "   "})
    void aTitleOfOnlySpacesIsMissing(String title) throws Exception {
        var response = ani.post("/api/reminders", body(title, null, "2027-01-11", "09:00", "UTC"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_input\",\"fields\":{\"title\":\"missing\"}}");
        assertThat(saved()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\\u0000", "a\\ud800"})
    void textTheDatabaseCannotHoldIsRefusedNotAnError(String text) throws Exception {
        var response = ani.post("/api/reminders", body(text, text, "2027-01-11", "09:00", "UTC"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(saved()).isZero();
    }

    @ParameterizedTest
    @CsvSource({"9999-12-31, 23:59, UTC, 201", "9999-12-31, 23:59, America/New_York, 400", "0000-01-01, 00:00, UTC, 400"})
    void noYearEndsInAServerError(String date, String time, String zone, int status) throws Exception {
        assertThat(ani.post("/api/reminders", body("t", null, date, time, zone)).statusCode()).isEqualTo(status);
    }

    @Test
    void theLongestTextsAreSaved() throws Exception {
        var response = ani.post("/api/reminders",
                body("\uD83D\uDD11".repeat(100), "\uD83D\uDD11".repeat(1000), "2027-01-11", "09:00", "UTC"));

        assertThat(response.statusCode()).isEqualTo(201);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "{", "{\"title\":1}"})
    void aBodyThatCannotBeReadIsRefused(String json) throws Exception {
        var response = ani.post("/api/reminders", json);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_input\",\"fields\":{}}");
        assertThat(saved()).isZero();
    }

    private static final String REQUEST_ID = "0f8b6c1e-2d4a-4b7f-9a3e-5c1d2e3f4a5b";

    private static String once(String title, String description, String time) {
        return body(title, description, "2027-01-11", time, "UTC")
                .replace("{", "{\"requestId\":\"" + REQUEST_ID + "\",");
    }

    @Test
    void theSameRequestAgainChangesTheReminderItMadeAndAnswersAsACreate() throws Exception {
        ani.post("/api/reminders", once("Pay rent", "Owner", "09:00"));

        var again = ani.post("/api/reminders", once("Pay the rent", null, "10:00"));

        assertThat(again.statusCode()).isEqualTo(201);
        assertThat(again.body()).isEqualTo(
                "{\"id\":1,\"title\":\"Pay the rent\",\"description\":null,\"dueAt\":\"2027-01-11T10:00:00Z\"}");
        assertThat(ani.get("/api/reminders").body()).startsWith("{\"data\":[" + again.body() + "]");
        assertThat(saved()).isEqualTo(1);
    }

    @Test
    void anotherUsersRequestIdHasNoEffect() throws Exception {
        String anis = ani.post("/api/reminders", once("Ani's", null, "09:00")).body();
        var budi = SignedInClient.signUp(port, "budi@example.com");

        var response = budi.post("/api/reminders", once("Budi's", null, "10:00"));

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).contains("\"title\":\"Budi's\"").doesNotContain("\"id\":1,");
        assertThat(ani.get("/api/reminders").body()).startsWith("{\"data\":[" + anis + "]");
        assertThat(saved()).isEqualTo(2);
    }

    @Test
    void withoutARequestIdEveryCreateIsANewReminder() throws Exception {
        String twice = body("t", null, "2027-01-11", "09:00", "UTC");

        ani.post("/api/reminders", twice);
        ani.post("/api/reminders", twice.replace("{", "{\"requestId\":null,"));

        assertThat(saved()).isEqualTo(2);
    }

    /** Both inserts are held back by a lock on the table and then let go together. */
    @Test
    void twoCreatesWithOneRequestIdAtTheSameMomentLeaveOneReminderAndBothAreCreated() throws Exception {
        var sent = new ArrayList<CompletableFuture<HttpResponse<String>>>();

        transaction.executeWithoutResult(status -> {
            db.sql("LOCK TABLE reminders IN SHARE MODE").update();
            for (int i = 0; i < 2; i++) {
                sent.add(CompletableFuture.supplyAsync(() -> {
                    try {
                        return ani.post("/api/reminders", once("Pay rent", null, "09:00"));
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                }));
            }
            long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            while (db.sql("SELECT count(*) FROM pg_locks WHERE NOT granted").query(Integer.class).single() < 2) {
                assertThat(System.nanoTime()).as("both inserts wait").isLessThan(deadline);
                Thread.onSpinWait();
            }
        });

        var responses = sent.stream().map(CompletableFuture::join).toList();
        assertThat(responses).extracting(HttpResponse::statusCode).containsExactly(201, 201);
        assertThat(responses.get(0).body()).isEqualTo(responses.get(1).body());
        assertThat(saved()).isEqualTo(1);
    }

    @Test
    void creatingNeedsASessionAndTheCsrfToken() throws Exception {
        String valid = body("t", null, "2027-01-11", "09:00", "UTC");

        var signedOut = new SignedInClient(port, "SESSION=none").post("/api/reminders", valid);
        var noToken = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/reminders"))
                        .header("Content-Type", "application/json")
                        .header("Cookie", ani.sessionCookie())
                        .POST(HttpRequest.BodyPublishers.ofString(valid))
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(signedOut.statusCode()).isEqualTo(401);
        assertThat(noToken.statusCode()).isEqualTo(403);
        assertThat(saved()).isZero();
    }
}
