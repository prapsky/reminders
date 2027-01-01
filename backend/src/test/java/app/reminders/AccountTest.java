package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.stream.Stream;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AccountTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    private final HttpClient client = HttpClient.newHttpClient();
    private static final String TOKEN = "3f1c9a52-6f0e-4a4e-9d55-2f4b8f7d0c11"; // cookie and header only have to match

    @BeforeEach
    void emptyTables() {
        TestPostgres.emptyTables(db);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> signUpRaw(String body, String cookies) throws Exception {
        return send(request("/api/account")
                .header("Content-Type", "application/json")
                .header("Cookie", "XSRF-TOKEN=" + TOKEN + cookies)
                .header("X-XSRF-TOKEN", TOKEN)
                .POST(BodyPublishers.ofString(body)));
    }

    private HttpResponse<String> signUp(String email, String password) throws Exception {
        return signUpRaw("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}", "");
    }

    private static String sessionCookie(HttpResponse<String> response) {
        return response.headers().allValues("set-cookie").stream()
                .filter(c -> c.startsWith("SESSION="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no session cookie"));
    }

    private static String pair(String setCookie) {
        return setCookie.substring(0, setCookie.indexOf(';'));
    }

    @Test
    void aNewAccountIsSignedIn() throws Exception {
        var response = signUp("  dewi@example.com ", "abcd1234");

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).isEqualTo("{\"email\":\"dewi@example.com\"}");
        String cookie = sessionCookie(response);
        assertThat(cookie).contains("HttpOnly").contains("SameSite=Lax");
        // signed out, any other /api path is 401
        assertThat(send(request("/api/nope").header("Cookie", pair(cookie))).statusCode()).isEqualTo(404);
    }

    @Test
    void signingInChangesTheSessionId() throws Exception {
        String first = pair(sessionCookie(signUp("dewi@example.com", "abcd1234")));

        var second = signUpRaw("{\"email\":\"ani@example.com\",\"password\":\"abcd1234\"}", "; " + first);

        assertThat(pair(sessionCookie(second))).isNotEqualTo(first);
        assertThat(send(request("/api/nope").header("Cookie", first)).statusCode()).isEqualTo(401);
    }

    @Test
    void thePasswordIsStoredOnlyAsABcryptHashOfExactlyWhatWasTyped() throws Exception {
        signUp("dewi@example.com", " abcd12 ");

        String hash = db.sql("SELECT password_hash FROM users").query(String.class).single();
        assertThat(hash).startsWith("$2a$12$");
        assertThat(new BCryptPasswordEncoder().matches(" abcd12 ", hash)).isTrue();
    }

    private static String body(String error) {
        return "{\"error\":\"" + error + "\",\"fields\":{}}";
    }

    private long accounts() {
        return db.sql("SELECT count(*) FROM users").query(Long.class).single();
    }

    static Stream<Arguments> invalidFields() {
        String long255 = "a".repeat(243) + "@example.com";
        return Stream.of(
                arguments("{\"password\":\"abcd1234\"}", "\"email\":\"missing\""),
                arguments(json("   ", "abcd1234"), "\"email\":\"missing\""),
                arguments(json("dewi", "abcd1234"), "\"email\":\"not_valid\""),
                arguments(json("dewi@example", "abcd1234"), "\"email\":\"not_valid\""),
                arguments(json("de wi@example.com", "abcd1234"), "\"email\":\"not_valid\""),
                arguments(json("dewi\\u0000@example.com", "abcd1234"), "\"email\":\"not_valid\""),
                // shaped like an address, but the mailer would not send to it
                arguments(json("a..b@example.com", "abcd1234"), "\"email\":\"not_valid\""),
                arguments(json("dot.@example.com", "abcd1234"), "\"email\":\"not_valid\""),
                arguments(json(".dot@example.com", "abcd1234"), "\"email\":\"not_valid\""),
                arguments(json("john,doe@example.com", "abcd1234"), "\"email\":\"not_valid\""),
                arguments(json("john(1)@example.com", "abcd1234"), "\"email\":\"not_valid\""),
                arguments(json("john<doe>@example.com", "abcd1234"), "\"email\":\"not_valid\""),
                arguments(json("john:doe@example.com", "abcd1234"), "\"email\":\"not_valid\""),
                arguments(json("\\\"q@example.com", "abcd1234"), "\"email\":\"not_valid\""),
                arguments(json("john@example,org.com", "abcd1234"), "\"email\":\"not_valid\""),
                arguments(json("a..b@example.com", "abc"), "\"email\":\"not_valid\",\"password\":\"too_short\""),
                arguments(json(long255, "abcd1234"), "\"email\":\"too_long\""),
                arguments("{\"email\":\"dewi@example.com\"}", "\"password\":\"missing\""),
                arguments(json("dewi@example.com", ""), "\"password\":\"missing\""),
                arguments(json("dewi@example.com", "abcd123"), "\"password\":\"too_short\""),
                // 7 code points in 14 UTF-16 units
                arguments(json("dewi@example.com", "\uD83D\uDD11".repeat(7)), "\"password\":\"too_short\""),
                arguments(json("dewi@example.com", "a".repeat(73)), "\"password\":\"too_long\""),
                // 37 characters, 74 bytes
                arguments(json("dewi@example.com", "é".repeat(37)), "\"password\":\"too_long\""),
                arguments("{}", "\"email\":\"missing\",\"password\":\"missing\""));
    }

    private static String json(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    @ParameterizedTest
    @MethodSource("invalidFields")
    void invalidFieldsAreAllNamedAndNoAccountIsCreated(String request, String fields) throws Exception {
        var response = signUpRaw(request, "");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_input\",\"fields\":{" + fields + "}}");
        assertThat(accounts()).isZero();
    }

    static Stream<Arguments> limits() {
        return Stream.of(
                arguments("a".repeat(242) + "@example.com", "abcd1234"), // 254 characters
                arguments("dewi@example.com", "a".repeat(72)),
                arguments("dewi@example.com", "é".repeat(36)), // 72 bytes
                arguments("dewi@example.com", "\uD83D\uDD11".repeat(8)),
                arguments("o'brien+x@example.com", "abcd1234"),
                arguments("josé@example.com", "abcd1234"),
                arguments("user@bücher.example", "abcd1234"));
    }

    @ParameterizedTest
    @MethodSource("limits")
    void valuesAtTheLimitsAreAccepted(String email, String password) throws Exception {
        assertThat(signUp(email, password).statusCode()).isEqualTo(201);
    }

    @ParameterizedTest
    @CsvSource({"dewi@example.com,Dewi@Example.com", "émile@example.com,Émile@example.com"})
    void anEmailHasOneAccountWhateverTheCapitals(String first, String again) throws Exception {
        signUp(first, "abcd1234");

        var response = signUp(again, "other-password");

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).isEqualTo(body("email_taken"));
        assertThat(response.headers().allValues("set-cookie")).noneMatch(c -> c.startsWith("SESSION="));
        assertThat(accounts()).isEqualTo(1);
    }

    @Test
    void twoSignUpsAtTheSameMomentGiveOneAccount() throws Exception {
        for (int round = 1; round <= 5; round++) {
            String email = "dewi" + round + "@example.com";
            var request = request("/api/account")
                    .header("Content-Type", "application/json")
                    .header("Cookie", "XSRF-TOKEN=" + TOKEN)
                    .header("X-XSRF-TOKEN", TOKEN)
                    .POST(BodyPublishers.ofString(json(email, "abcd1234")))
                    .build();

            var one = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
            var two = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());

            assertThat(List.of(one.get().statusCode(), two.get().statusCode())).containsExactlyInAnyOrder(201, 409);
            assertThat(accounts()).isEqualTo(round);
        }
    }

    @Test
    void signUpWithoutCsrfTokenIsForbidden() throws Exception {
        var response = send(request("/api/account")
                .header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(json("dewi@example.com", "abcd1234"))));

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(accounts()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"email\":918273645,\"password\":\"abcd1234\"}",
        "{\"email\":\"dewi@example.com\",\"password\":918273645}",
        "{\"email\":\"dewi@example.com\",\"password\":91827.3645}",
        "{\"email\":\"dewi@example.com\",\"password\":true}",
        "{\"email\":\"dewi@example.com\",\"password\":[\"secret-918273645\"]}",
        "{\"email\":\"dewi@example.com\",\"password\":secret918273645}",
        "[\"secret-918273645\"]",
        "null",
        ""
    })
    void aBodyThatIsNotTheExpectedJsonIsRefusedAndNotLogged(String request, CapturedOutput output) throws Exception {
        var response = signUpRaw(request, "");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo(body("invalid_input"));
        assertThat(accounts()).isZero();
        assertThat(output.getAll()).doesNotContain("918273645", "91827");
    }

    @Test
    void thePasswordIsInNoLogEvenAtDebugLevelAndInNoResponse(CapturedOutput output) throws Exception {
        var logging = LoggingSystem.get(getClass().getClassLoader());
        logging.setLogLevel("org.springframework", LogLevel.DEBUG);
        try {
            var created = signUp("dewi@example.com", "secret-918273645");
            var taken = signUp("dewi@example.com", "secret-918273645");

            assertThat(created.body() + taken.body()).doesNotContain("918273645");
            assertThat(output.getAll()).contains("/api/account").doesNotContain("918273645");
        } finally {
            logging.setLogLevel("org.springframework", null);
        }
    }
}
