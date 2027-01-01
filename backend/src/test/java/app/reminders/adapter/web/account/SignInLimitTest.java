package app.reminders.adapter.web.account;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.support.TestPostgres;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SignInLimitTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    @MockitoBean
    Clock clock;

    @TestBean
    PasswordEncoder passwords;

    static PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(4);
    }

    private final HttpClient client = HttpClient.newHttpClient();
    private static final String TOKEN = "3f1c9a52-6f0e-4a4e-9d55-2f4b8f7d0c11";
    private static final Instant START = Instant.parse("2027-01-11T09:00:00Z");

    @BeforeEach
    void emptyTables() {
        TestPostgres.emptyTables(db);
        after(Duration.ZERO);
    }

    private void after(Duration elapsed) {
        Mockito.when(clock.instant()).thenReturn(START.plus(elapsed));
    }

    private HttpRequest request(String path, String email, String password) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("Cookie", "XSRF-TOKEN=" + TOKEN)
                .header("X-XSRF-TOKEN", TOKEN)
                .POST(BodyPublishers.ofString("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .build();
    }

    private void signUp(String email) throws Exception {
        assertThat(trySignUp(email).statusCode()).isEqualTo(201);
    }

    private HttpResponse<String> trySignUp(String email) throws Exception {
        return client.send(request("/api/account", email, "abcd1234"), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> signIn(String email, String password) throws Exception {
        return client.send(request("/api/session", email, password), HttpResponse.BodyHandlers.ofString());
    }

    private int status(String email, String password) throws Exception {
        return signIn(email, password).statusCode();
    }

    private void fail(String email, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            assertThat(status(email, "wrong-password")).isEqualTo(401);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"dewi@example.com", "nobody@example.com"})
    void afterFiveFailuresEvenTheRightPasswordWaits15Minutes(String email) throws Exception {
        signUp("dewi@example.com");
        fail(email, 4);
        after(Duration.ofMinutes(14));
        fail(email.toUpperCase(), 1);

        var refused = signIn(email, "abcd1234");

        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.body()).isEqualTo("{\"error\":\"too_many_attempts\",\"fields\":{}}");
        assertThat(refused.headers().firstValue("retry-after")).hasValue("900");
        after(Duration.ofMinutes(29).minusMillis(500));
        assertThat(signIn(email, "abcd1234").headers().firstValue("retry-after")).hasValue("1");
        after(Duration.ofMinutes(29));
        assertThat(status(email, "abcd1234")).isEqualTo(email.startsWith("dewi") ? 200 : 401);
    }

    @Test
    void failuresOlderThan15MinutesAreForgotten() throws Exception {
        fail("dewi@example.com", 4);
        fail("ani@example.com", 1);
        after(Duration.ofMinutes(15));

        fail("dewi@example.com", 5);

        assertThat(db.sql("SELECT count(*) FROM sign_in_failures").query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void aSignInThatSucceedsClearsTheCountOfThatEmail() throws Exception {
        signUp("dewi@example.com");
        fail("dewi@example.com", 4);
        assertThat(status("dewi@example.com", "abcd1234")).isEqualTo(200);

        fail("dewi@example.com", 5);
    }

    @Test
    void fiftyFailuresFromOneAddressStopEveryEmail() throws Exception {
        signUp("dewi@example.com");
        for (int i = 0; i < 9; i++) {
            fail("guess" + i + "@example.com", 5);
        }
        fail("guess9@example.com", 4);
        assertThat(status("dewi@example.com", "abcd1234")).isEqualTo(200);
        fail("guess10@example.com", 1);

        assertThat(status("dewi@example.com", "abcd1234")).isEqualTo(429);
        assertThat(status("other@example.com", "wrong-password")).isEqualTo(429);
    }

    @Test
    void aRefusedAttemptCountsForNeitherEmailNorAddress() throws Exception {
        fail("dewi@example.com", 5);
        for (int i = 0; i < 50; i++) {
            assertThat(status("dewi@example.com", "wrong-password")).isEqualTo(429);
        }

        assertThat(status("ani@example.com", "wrong-password")).isEqualTo(401);
    }

    @Test
    void requestsAtTheSameMomentDoNotSlipPastTheLimit() throws Exception {
        var sent = new ArrayList<CompletableFuture<HttpResponse<String>>>();
        for (int i = 0; i < 20; i++) {
            sent.add(client.sendAsync(
                    request("/api/session", "dewi@example.com", "wrong-password"),
                    HttpResponse.BodyHandlers.ofString()));
        }

        var statuses = sent.stream().map(f -> f.join().statusCode()).toList();

        assertThat(statuses).filteredOn(s -> s == 401).hasSize(5);
        assertThat(statuses).filteredOn(s -> s == 429).hasSize(15);
    }

    @Test
    void afterTwentySignUpsAnAddressWaits15MinutesAndTakenEmailsCount() throws Exception {
        signUp("dewi@example.com");
        for (int i = 0; i < 10; i++) {
            assertThat(trySignUp("dewi@example.com").statusCode()).isEqualTo(409);
        }
        for (int i = 0; i < 9; i++) {
            signUp("new" + i + "@example.com");
        }

        var refused = trySignUp("late@example.com");

        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.body()).isEqualTo("{\"error\":\"too_many_attempts\",\"fields\":{}}");
        assertThat(refused.headers().firstValue("retry-after")).hasValue("900");
        assertThat(refused.headers().allValues("set-cookie")).noneMatch(c -> c.startsWith("SESSION="));
        assertThat(trySignUp("dewi@example.com").statusCode()).isEqualTo(429);
        assertThat(status("late@example.com", "abcd1234")).isEqualTo(401);
        assertThat(status("dewi@example.com", "abcd1234")).isEqualTo(200);
        after(Duration.ofMinutes(15));
        signUp("late@example.com");
    }

    @Test
    void signUpsAtTheSameMomentDoNotSlipPastTheLimit() throws Exception {
        var sent = new ArrayList<CompletableFuture<HttpResponse<String>>>();
        for (int i = 0; i < 25; i++) {
            sent.add(client.sendAsync(
                    request("/api/account", "new" + i + "@example.com", "abcd1234"), HttpResponse.BodyHandlers.ofString()));
        }

        var statuses = sent.stream().map(f -> f.join().statusCode()).toList();

        assertThat(statuses).filteredOn(s -> s == 201).hasSize(20);
        assertThat(statuses).filteredOn(s -> s == 429).hasSize(5);
    }
}
