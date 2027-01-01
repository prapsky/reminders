package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** What AccountTest does not cover of POST /api/account. */
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SignUpCheckTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    private final HttpClient client = HttpClient.newHttpClient();
    private static final String TOKEN = "3f1c9a52-6f0e-4a4e-9d55-2f4b8f7d0c11";

    @BeforeEach
    void emptyTables() {
        TestPostgres.emptyTables(db);
    }

    private HttpRequest request(String email, String password, String contentType, String headerToken) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/account"))
                .header("Content-Type", contentType)
                .header("Cookie", "XSRF-TOKEN=" + TOKEN)
                .header("X-XSRF-TOKEN", headerToken)
                .POST(BodyPublishers.ofString("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .build();
    }

    private HttpResponse<String> signUp(String email, String password) throws Exception {
        return client.send(request(email, password, "application/json", TOKEN), HttpResponse.BodyHandlers.ofString());
    }

    private long accounts() {
        return db.sql("SELECT count(*) FROM users").query(Long.class).single();
    }

    @Test
    void aWrongCsrfTokenOrContentTypeCreatesNothing() throws Exception {
        var wrongToken = client.send(
                request("dewi@example.com", "abcd1234", "application/json", "other"),
                HttpResponse.BodyHandlers.ofString());
        var wrongType = client.send(
                request("dewi@example.com", "abcd1234", "text/plain", TOKEN), HttpResponse.BodyHandlers.ofString());

        assertThat(wrongToken.statusCode()).isEqualTo(403);
        assertThat(wrongToken.body()).isEqualTo("{\"error\":\"forbidden\",\"fields\":{}}");
        assertThat(wrongType.statusCode()).isEqualTo(415);
        assertThat(wrongType.body()).isEqualTo("{\"error\":\"invalid_input\",\"fields\":{}}");
        assertThat(accounts()).isZero();
    }

    @Test
    void bothFieldsAreNamedAtOnceAndARefusedPasswordIsNeitherLoggedNorEchoed(CapturedOutput output)
            throws Exception {
        var logging = LoggingSystem.get(getClass().getClassLoader());
        logging.setLogLevel("org.springframework", LogLevel.DEBUG);
        try {
            var tooShort = signUp("dewi", "s3cr3t!");
            var tooLong = signUp("dewi@example.com", "secret-918273645".repeat(5));

            assertThat(tooShort.body()).isEqualTo(
                    "{\"error\":\"invalid_input\",\"fields\":{\"email\":\"not_valid\",\"password\":\"too_short\"}}");
            assertThat(tooLong.body()).doesNotContain("918273645");
            assertThat(output.getAll()).contains("/api/account").doesNotContain("s3cr3t!", "918273645");
        } finally {
            logging.setLogLevel("org.springframework", null);
        }
    }

    /** No-break, narrow no-break and ideographic spaces, which String.strip keeps, go like other outer spaces. */
    @Test
    void anEmailIsStrippedOfUnicodeSpacesAtSignUpAndSignInAndThePasswordIsNot() throws Exception {
        String password = "\u00a0abcd1234\u3000";

        var signedUp = signUp("\u00a0dewi@example.com\u3000", password);
        var signedIn = signIn("\u202fDewi@example.com\u2007", password);
        var strippedPassword = signIn("dewi@example.com", "abcd1234");

        assertThat(signedUp.statusCode()).isEqualTo(201);
        assertThat(signedUp.body()).isEqualTo("{\"email\":\"dewi@example.com\"}");
        assertThat(signedIn.statusCode()).isEqualTo(200);
        assertThat(strippedPassword.statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> signIn(String email, String password) throws Exception {
        var builder = HttpRequest.newBuilder(request(email, password, "application/json", TOKEN), (name, value) -> true)
                .uri(URI.create("http://localhost:" + port + "/api/session"));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Sign-up refuses it now; whoever already has it keeps the account. */
    @Test
    void anOlderAccountWithAnAddressTheMailerRefusesCanStillSignInAndDeleteItself() throws Exception {
        db.sql("INSERT INTO users (email, password_hash) VALUES ('a..b@example.com', :hash)")
                .param("hash", new BCryptPasswordEncoder(4).encode("abcd1234"))
                .update();

        var signedIn = signIn("a..b@example.com", "abcd1234");
        String session = signedIn.headers().allValues("set-cookie").stream()
                .filter(c -> c.startsWith("SESSION="))
                .findFirst()
                .orElseThrow()
                .split(";")[0];
        var deleted = client.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/account"))
                        .header("Cookie", "XSRF-TOKEN=" + TOKEN + "; " + session)
                        .header("X-XSRF-TOKEN", TOKEN)
                        .DELETE()
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(signedIn.statusCode()).isEqualTo(200);
        assertThat(deleted.statusCode()).isEqualTo(204);
        assertThat(accounts()).isZero();
    }

    @Test
    void aRefusedSecondSignUpLeavesTheFirstPassword() throws Exception {
        signUp("dewi@example.com", "abcd1234");
        signUp("DEWI@example.com", "other-password");

        String hash = db.sql("SELECT password_hash FROM users").query(String.class).single();
        assertThat(new BCryptPasswordEncoder().matches("abcd1234", hash)).isTrue();
    }

    @Test
    void manySignUpsAtOnceInDifferentCapitalsGiveOneAccount() throws Exception {
        var emails = List.of(
                "dewi@example.com", "Dewi@example.com", "DEWI@example.com", "dewi@Example.com",
                "dewi@example.COM", "DeWi@example.com", "dewI@example.com", "DEWI@EXAMPLE.COM");

        var sent = emails.stream()
                .map(e -> client.sendAsync(
                        request(e, "abcd1234", "application/json", TOKEN), HttpResponse.BodyHandlers.ofString()))
                .toList();
        var statuses = sent.stream().map(f -> f.join().statusCode()).sorted().toList();

        assertThat(statuses).isEqualTo(
                Stream.concat(Stream.of(201), Stream.generate(() -> 409).limit(7)).toList());
        assertThat(accounts()).isEqualTo(1);
    }
}
