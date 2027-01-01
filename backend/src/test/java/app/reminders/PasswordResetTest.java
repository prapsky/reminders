package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ch.qos.logback.classic.Level;
import org.mockito.Mockito;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

/** Resetting a password over HTTP, with real PostgreSQL and a real mail server on this computer. */
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PasswordResetTest {
    private static final Path FOLDER = folder(); // under target/, which a clean build empties
    private static final TestMail MAIL = TestMail.start(FOLDER);
    private static final String TOKEN = "3f1c9a52-6f0e-4a4e-9d55-2f4b8f7d0c11";
    private static final Instant START = Instant.parse("2027-01-11T09:00:00Z");
    private static final Pattern LINK =
            Pattern.compile("http://localhost:8080/reset-password#token=([A-Za-z0-9_-]+)\n");

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    @Autowired
    MailQueue queue;

    @MockitoBean
    Clock clock;

    @MockitoSpyBean
    SignIn signInStep;

    @MockitoSpyBean
    Mailer mailer;

    @MockitoSpyBean
    SignInFailureRepository failures;

    @Autowired
    WebApplicationContext context;

    @Autowired
    TransactionTemplate transaction;

    @TestBean
    PasswordEncoder passwords; // PasswordCostTest proves the real cost

    static PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(4);
    }

    @DynamicPropertySource
    static void mailGoesToTheCatcher(DynamicPropertyRegistry registry) {
        registry.add("reminders.mail.port", MAIL::port);
    }

    private static Path folder() {
        try {
            return Files.createTempDirectory(Path.of("target"), "reset-mails");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    @AfterAll
    static void stopTheCatcher() {
        MAIL.close();
    }

    @BeforeEach
    void emptyTablesAndMails() throws Exception {
        idle();
        TestPostgres.emptyTables(db);
        try (var files = Files.list(FOLDER)) {
            for (Path file : files.toList()) {
                Files.delete(file);
            }
        } catch (java.nio.file.NoSuchFileException nothingSentYet) {
            // the catcher makes the folder with its first mail
        }
        after(Duration.ZERO);
    }

    private void after(Duration elapsed) {
        Mockito.when(clock.instant()).thenReturn(START.plus(elapsed));
    }

    private HttpResponse<String> post(String path, String json) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .header("Cookie", "XSRF-TOKEN=" + TOKEN)
                        .header("X-XSRF-TOKEN", TOKEN)
                        .POST(BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> ask(String email) throws Exception {
        return post("/api/password-reset-requests", "{\"email\":\"" + email + "\"}");
    }

    private void idle() throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (queue.pending() > 0) {
            assertThat(System.nanoTime()).as("mails still waiting").isLessThan(deadline);
            Thread.sleep(5);
        }
    }

    private List<String> mails() throws InterruptedException {
        idle();
        return MAIL.mails();
    }

    private static String tokenIn(String mail) {
        var link = LINK.matcher(mail);
        assertThat(link.find()).as("a link in:%n%s", mail).isTrue();
        return link.group(1);
    }

    @Test
    void theLinkIsMailedToTheAddressAsItIsStored() throws Exception {
        SignedInClient.signUp(port, "Dewi@Example.com");

        var response = ask("  dewi@EXAMPLE.com ");

        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(response.body()).isEqualTo("{}");
        assertThat(mails()).singleElement().satisfies(mail -> {
            String token = tokenIn(mail);
            assertThat(token).hasSize(43); // 256 bits
            assertThat(mail).isEqualTo("""
                    To: Dewi@Example.com
                    From: reminders@localhost.localdomain
                    Subject: Set a new password

                    Someone asked to set a new password for your Reminders account.

                    Open this link to choose a new password:
                    http://localhost:8080/reset-password#token=%s

                    The link works once, for 1 hour.

                    If you did not ask for this, you can ignore this email. Your password stays the same.
                    """.formatted(token));
        });
    }

    @Test
    void anUnknownEmailGetsTheSameAnswerAndNoMail() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");

        var response = ask("ani@example.com");

        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(response.body()).isEqualTo("{}");
        assertThat(mails()).isEmpty();
    }

    private HttpResponse<String> reset(String token, String password) throws Exception {
        return post("/api/password-resets", "{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}");
    }

    private HttpResponse<String> signIn(String email, String password) throws Exception {
        return post("/api/session", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    private SignedInClient client(HttpResponse<String> signedIn) {
        String cookie = signedIn.headers().allValues("set-cookie").stream()
                .filter(c -> c.startsWith("SESSION="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no session cookie, status " + signedIn.statusCode()));
        return new SignedInClient(port, cookie.substring(0, cookie.indexOf(';')));
    }

    /** Asks for a link and takes the token from the newest mail. */
    private String link(String email) throws Exception {
        var before = mails();
        assertThat(ask(email).statusCode()).isEqualTo(202);
        var mails = new java.util.ArrayList<>(mails());
        mails.removeAll(before);
        assertThat(mails).hasSize(1);
        return tokenIn(mails.getFirst());
    }

    private long rows(String table) {
        return db.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    private static final String LINK_NOT_VALID = "{\"error\":\"link_not_valid\",\"fields\":{}}";

    @Test
    void aResetSetsThePasswordAndEndsEverySessionWithItsPhone() throws Exception {
        var first = SignedInClient.signUp(port, "dewi@example.com");
        var second = client(signIn("dewi@example.com", "abcd1234"));
        var other = SignedInClient.signUp(port, "ani@example.com");
        assertThat(second.put("/api/phone", "{\"endpoint\":\"https://fcm.googleapis.com/fcm/send/a\",\"keys\":"
                + "{\"p256dh\":\"" + TestPushKeys.generate().publicKey() + "\",\"auth\":\""
                + TestPushKeys.text(new byte[16]) + "\"}}").statusCode()).isEqualTo(204);
        String token = link("dewi@example.com");

        var response = reset(token, "new password");

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.headers().allValues("set-cookie")).noneMatch(c -> c.startsWith("SESSION="));
        assertThat(first.get("/api/account").statusCode()).isEqualTo(401);
        assertThat(second.get("/api/account").statusCode()).isEqualTo(401);
        assertThat(other.get("/api/account").statusCode()).isEqualTo(200);
        assertThat(rows("phones")).isZero();
        assertThat(signIn("dewi@example.com", "abcd1234").statusCode()).isEqualTo(401);
        var again = signIn("dewi@example.com", "new password");
        assertThat(again.statusCode()).isEqualTo(200);
        assertThat(client(again).get("/api/account").statusCode()).isEqualTo(200);
    }

    @Test
    void aResetThatFailsHalfwayChangesNothingAndTheLinkStillWorks() throws Exception {
        var dewi = SignedInClient.signUp(port, "dewi@example.com");
        String token = link("dewi@example.com");
        Mockito.doThrow(new IllegalStateException("boom")).when(failures).forgetUser(Mockito.anyLong());

        assertThat(reset(token, "new password").statusCode()).isEqualTo(500);

        assertThat(dewi.get("/api/account").statusCode()).isEqualTo(200);
        assertThat(signIn("dewi@example.com", "abcd1234").statusCode()).isEqualTo(200);
        Mockito.reset(failures);
        assertThat(reset(token, "new password").statusCode()).isEqualTo(204);
    }

    @Test
    void aResetFromASignedInSiteWorksAndSignsItOut() throws Exception {
        var dewi = SignedInClient.signUp(port, "dewi@example.com");
        String token = link("dewi@example.com");

        var response = dewi.post("/api/password-resets",
                "{\"token\":\"" + token + "\",\"password\":\"new password\"}");

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(dewi.get("/api/account").statusCode()).isEqualTo(401);
    }

    @Test
    void theLinkWorksOnceAndStopsTheOtherLinksOfTheAccount() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        String first = link("dewi@example.com");
        String second = link("dewi@example.com");

        assertThat(reset(second, "new password").statusCode()).isEqualTo(204);

        for (String token : List.of(second, first)) {
            var refused = reset(token, "third password");
            assertThat(refused.statusCode()).isEqualTo(400);
            assertThat(refused.body()).isEqualTo(LINK_NOT_VALID);
        }
        assertThat(signIn("dewi@example.com", "new password").statusCode()).isEqualTo(200);
    }

    @Test
    void theLinkStopsAfterOneHour() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        String token = link("dewi@example.com");

        after(Duration.ofHours(1));
        assertThat(reset(token, "new password").body()).isEqualTo(LINK_NOT_VALID);
        assertThat(signIn("dewi@example.com", "abcd1234").statusCode()).isEqualTo(200);

        after(Duration.ofHours(1).minusSeconds(1));
        assertThat(reset(token, "new password").statusCode()).isEqualTo(204);
    }

    @Test
    void aWrongNewPasswordDoesNotUseUpTheLink() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        String token = link("dewi@example.com");

        assertThat(reset(token, "short").body())
                .isEqualTo("{\"error\":\"invalid_input\",\"fields\":{\"password\":\"too_short\"}}");
        assertThat(reset(token, "a".repeat(73)).body())
                .isEqualTo("{\"error\":\"invalid_input\",\"fields\":{\"password\":\"too_long\"}}");
        assertThat(reset(token, "new password").statusCode()).isEqualTo(204);
    }

    @Test
    void aTokenNobodyWasSentDoesNotWork() throws Exception {
        assertThat(reset("A".repeat(43), "new password").body()).isEqualTo(LINK_NOT_VALID);
        assertThat(reset("x".repeat(5000), "new password").body()).isEqualTo(LINK_NOT_VALID);
    }

    @Test
    void aResetForgetsTheFailedSignIns() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        for (int i = 0; i < 5; i++) {
            signIn("dewi@example.com", "wrong-password");
        }
        assertThat(signIn("dewi@example.com", "abcd1234").statusCode()).isEqualTo(429);

        assertThat(reset(link("dewi@example.com"), "new password").statusCode()).isEqualTo(204);

        assertThat(signIn("dewi@example.com", "new password").statusCode()).isEqualTo(200);
    }

    @Test
    void onlyAHashOfTheTokenIsStored() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        String token = link("dewi@example.com");

        assertThat(db.sql("SELECT encode(token_hash, 'hex') FROM password_resets").query(String.class).single())
                .isEqualTo(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                        .digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        assertThat(db.sql("SELECT t::text FROM password_resets t").query(String.class).single())
                .doesNotContain(token);
    }

    @Test
    void oneLinkUsedManyTimesAtTheSameMomentWorksOnce() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        String token = link("dewi@example.com");

        assertThat(atOnce(8, i -> reset(token, "new password " + i).statusCode()))
                .containsOnlyOnce(204)
                .containsOnly(204, 400);
    }

    @Test
    void twoLinksOfOneAccountAtTheSameMomentSetThePasswordOnce() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        var tokens = List.of(link("dewi@example.com"), link("dewi@example.com"));

        assertThat(atOnce(2, i -> reset(tokens.get(i), "new password").statusCode()))
                .containsExactlyInAnyOrder(204, 400);
    }

    /**
     * The password has been checked and the session is not stored yet: a reset that ends now cannot see the session,
     * which must count no more all the same.
     */
    @Test
    void aSignInThatOverlapsTheResetGivesNoSessionThatWorks() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        String token = link("dewi@example.com");
        Mockito.doAnswer(call -> {
                    assertThat(reset(token, "new password").statusCode()).isEqualTo(204);
                    return call.callRealMethod();
                })
                .when(signInStep)
                .signIn(Mockito.anyLong(), Mockito.anyInt(), Mockito.any(), Mockito.any());

        var signedIn = signIn("dewi@example.com", "abcd1234");

        assertThat(signedIn.statusCode()).isEqualTo(200); // the password was right when it was looked at
        var session = client(signedIn);
        assertThat(session.get("/api/account").statusCode()).isEqualTo(401);
        assertThat(session.get("/api/reminders").statusCode()).isEqualTo(401);
        assertThat(session.delete("/api/account").statusCode()).isEqualTo(401);
        assertThat(rows("users")).isEqualTo(1);
    }

    /** Both wait for the same lock, in the order they came. */
    @ParameterizedTest
    @CsvSource({"true, 204, 400", "false, 204, 204"})
    void aResetAndADeletionAtTheSameMomentFailNeither(boolean deletionFirst, int first, int second) throws Exception {
        var dewi = SignedInClient.signUp(port, "dewi@example.com");
        dewi.post("/api/reminders",
                "{\"title\":\"Pay rent\",\"date\":\"2099-01-11\",\"time\":\"09:00\",\"timeZone\":\"UTC\"}");
        String token = link("dewi@example.com");
        Callable<Integer> deletion = () -> dewi.delete("/api/account").statusCode();
        Callable<Integer> reset = () -> reset(token, "new password").statusCode();
        var tasks = new ArrayList<FutureTask<Integer>>();

        transaction.executeWithoutResult(status -> {
            db.sql("SELECT id FROM users FOR UPDATE").query(Long.class).list();
            tasks.add(startAndWaitForTheLock(deletionFirst ? deletion : reset, 1));
            tasks.add(startAndWaitForTheLock(deletionFirst ? reset : deletion, 2));
        });

        assertThat(tasks.get(0).get(20, TimeUnit.SECONDS)).isEqualTo(first);
        assertThat(tasks.get(1).get(20, TimeUnit.SECONDS)).isEqualTo(second);
        assertThat(rows("users") + rows("spring_session") + rows("password_resets")).isZero();
    }

    private FutureTask<Integer> startAndWaitForTheLock(Callable<Integer> call, int waiting) {
        var task = new FutureTask<>(call);
        Thread.ofVirtual().start(task);
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        // outside the transaction's connection the count is the same
        while (db.sql("SELECT count(*) FROM pg_locks WHERE NOT granted").query(Integer.class).single() < waiting) {
            assertThat(task.isDone()).as("ended without waiting").isFalse();
            assertThat(System.nanoTime()).as("not waiting").isLessThan(deadline);
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        }
        return task;
    }

    @Test
    void anAccountGetsThreeLinksAnHour() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        for (int i = 0; i < 3; i++) {
            link("dewi@example.com");
        }

        var fourth = ask("dewi@example.com");

        assertThat(fourth.statusCode()).isEqualTo(202);
        assertThat(fourth.body()).isEqualTo("{}");
        assertThat(mails()).hasSize(3);

        after(Duration.ofHours(1).minusSeconds(1));
        ask("dewi@example.com");
        assertThat(mails()).hasSize(3);

        after(Duration.ofHours(1));
        link("dewi@example.com");
        assertThat(rows("password_resets")).isEqualTo(1); // the expired ones are gone
    }

    @Test
    void aUsedLinkStillCounts() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        link("dewi@example.com");
        link("dewi@example.com");
        assertThat(reset(link("dewi@example.com"), "new password").statusCode()).isEqualTo(204);

        ask("dewi@example.com");

        assertThat(mails()).hasSize(3);
    }

    @Test
    void requestsAtTheSameMomentGetNoMoreThanThreeLinks() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");

        assertThat(atOnce(10, i -> ask("dewi@example.com").statusCode())).containsOnly(202);

        assertThat(mails()).hasSize(3);
        assertThat(rows("password_resets")).isEqualTo(3);
    }

    @Test
    void anAddressGetsTwentyRequestsAnHourAlsoAllAtTheSameMoment() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");

        var responses = atOnce(30, i -> ask("nobody" + i + "@example.com"));

        assertThat(responses).allSatisfy(response -> {
            assertThat(response.statusCode()).isEqualTo(202);
            assertThat(response.body()).isEqualTo("{}");
        });
        assertThat(rows("password_reset_requests")).isEqualTo(20);
        assertThat(ask("dewi@example.com").statusCode()).isEqualTo(202);
        assertThat(mails()).isEmpty();

        after(Duration.ofHours(1));
        link("dewi@example.com");
        assertThat(rows("password_reset_requests")).isEqualTo(1);
    }

    /** A mail server that never answers, and one that refuses: the reply is the same and does not wait. */
    @Test
    void theReplyDoesNotWaitForTheMailServerNorShowItsFailure(CapturedOutput output) throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        var mailServerAnswers = new CountDownLatch(1);
        Mockito.doAnswer(call -> {
                    mailServerAnswers.await(20, TimeUnit.SECONDS);
                    throw new MailNotSentException("SocketTimeoutException");
                })
                .when(mailer)
                .send(Mockito.any(), Mockito.any(), Mockito.any());

        var response = ask("dewi@example.com");

        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(response.body()).isEqualTo("{}");
        assertThat(queue.pending()).isEqualTo(1); // still at it
        mailServerAnswers.countDown();
        idle();
        assertThat(output).contains("The mail was not sent: SocketTimeoutException");
    }

    /** Also at debug and trace level, where Spring and the database driver name what they were given. */
    @Test
    void theTokenAndThePasswordAreInNoLog(CapturedOutput output) throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        var levels = List.of("org.springframework", "app.reminders", "org.postgresql").stream()
                .map(name -> (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(name))
                .toList();
        var before = levels.stream().map(ch.qos.logback.classic.Logger::getLevel).toList();
        levels.forEach(logger -> logger.setLevel(Level.TRACE));
        String token;
        try {
            token = link("Dewi@example.com");
            reset(token, "short");
            reset(token, "new password");
            reset(token, "new password");
            post("/api/password-resets", "{\"token\":\"" + token + "\",\"password\":\"x");
        } finally {
            for (int i = 0; i < levels.size(); i++) {
                levels.get(i).setLevel(before.get(i));
            }
        }

        assertThat(output).contains("ResetRequest"); // the logs were really on
        assertThat(output).doesNotContain(token).doesNotContain("new password");
    }

    /** The service has no way to the request's headers; this shows that nothing else puts them in. */
    @Test
    void theLinkStartsWithTheSettingWhateverHostTheRequestNames() throws Exception {
        SignedInClient.signUp(port, "dewi@example.com");
        var controllerOnly = MockMvcBuilders.webAppContextSetup(context).build();

        controllerOnly.perform(MockMvcRequestBuilders.post("http://evil.example.com/api/password-reset-requests")
                        .header("Host", "evil.example.com")
                        .header("X-Forwarded-Host", "evil.example.com")
                        .contentType("application/json")
                        .content("{\"email\":\"dewi@example.com\"}"))
                .andExpect(MockMvcResultMatchers.status().isAccepted());

        assertThat(mails()).singleElement().satisfies(mail -> {
            tokenIn(mail);
            assertThat(mail).doesNotContain("evil");
        });
    }

    private interface Numbered<T> {
        T run(int number) throws Exception;
    }

    private static <T> List<T> atOnce(int times, Numbered<T> call) throws Exception {
        try (var threads = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = java.util.stream.IntStream.range(0, times)
                    .<java.util.concurrent.Callable<T>>mapToObj(i -> () -> call.run(i))
                    .toList();
            var results = new java.util.ArrayList<T>();
            for (var result : threads.invokeAll(tasks)) {
                results.add(result.get());
            }
            return results;
        }
    }
}
