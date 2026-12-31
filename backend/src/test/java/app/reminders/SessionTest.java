package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

/** GET /api/account and /api/session. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SessionTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    private final HttpClient client = HttpClient.newHttpClient();
    private static final String TOKEN = "3f1c9a52-6f0e-4a4e-9d55-2f4b8f7d0c11";
    private static final String SIGNED_OUT = "{\"error\":\"signed_out\",\"fields\":{}}";

    @BeforeEach
    void emptyTables() {
        TestPostgres.emptyTables(db);
    }

    private HttpResponse<String> send(String method, String path, String body, String session) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("Cookie", "XSRF-TOKEN=" + TOKEN + (session == null ? "" : "; " + session))
                .header("X-XSRF-TOKEN", TOKEN)
                .method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(body));
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String json(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private HttpResponse<String> signUp(String email) throws Exception {
        return send("POST", "/api/account", json(email, "abcd1234"), null);
    }

    private HttpResponse<String> signIn(String email, String password) throws Exception {
        return send("POST", "/api/session", json(email, password), null);
    }

    private static String setCookie(HttpResponse<String> response) {
        return response.headers().allValues("set-cookie").stream()
                .filter(c -> c.startsWith("SESSION="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no session cookie: " + response.headers().map()));
    }

    private static String session(HttpResponse<String> response) {
        String cookie = setCookie(response);
        return cookie.substring(0, cookie.indexOf(';'));
    }

    @Test
    void aReturningUserSignsInAndOut() throws Exception {
        signUp("dewi@example.com");

        var signedIn = signIn("  DEWI@example.com ", "abcd1234");

        assertThat(signedIn.statusCode()).isEqualTo(200);
        // the address as it was at sign-up
        assertThat(signedIn.body()).isEqualTo("{\"email\":\"dewi@example.com\"}");
        String session = session(signedIn);
        var account = send("GET", "/api/account", null, session);
        assertThat(account.statusCode()).isEqualTo(200);
        assertThat(account.body()).isEqualTo("{\"email\":\"dewi@example.com\"}");

        assertThat(send("DELETE", "/api/session", null, session).statusCode()).isEqualTo(204);

        var after = send("GET", "/api/account", null, session);
        assertThat(after.statusCode()).isEqualTo(401);
        assertThat(after.body()).isEqualTo(SIGNED_OUT);
    }

    @Test
    void signedOutVisitorsAreRefused() throws Exception {
        assertThat(send("GET", "/api/account", null, null).body()).isEqualTo(SIGNED_OUT);
        assertThat(send("DELETE", "/api/session", null, null).body()).isEqualTo(SIGNED_OUT);
    }

    @Test
    void aWrongPasswordAndAnUnknownEmailGetTheSameAnswer() throws Exception {
        signUp("dewi@example.com");

        var wrongPassword = signIn("dewi@example.com", "abcd1235");
        var unknownEmail = signIn("ani@example.com", "abcd1234");

        for (var response : new HttpResponse<?>[] {wrongPassword, unknownEmail}) {
            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(response.body()).isEqualTo("{\"error\":\"wrong_credentials\",\"fields\":{}}");
            assertThat(response.headers().allValues("set-cookie")).noneMatch(c -> c.startsWith("SESSION"));
        }
    }

    @Test
    void signInNamesTheFieldsItCannotUse() throws Exception {
        assertThat(send("POST", "/api/session", "{}", null).body())
                .isEqualTo("{\"error\":\"invalid_input\",\"fields\":{\"email\":\"missing\",\"password\":\"missing\"}}");
        assertThat(signIn("dewi", "a".repeat(73)).body())
                .isEqualTo("{\"error\":\"invalid_input\",\"fields\":{\"email\":\"not_valid\",\"password\":\"too_long\"}}");
        // a short password is only a wrong one
        assertThat(signIn("dewi@example.com", "abc").statusCode()).isEqualTo(401);
    }

    @Test
    void signInNeedsTheCsrfToken() throws Exception {
        signUp("dewi@example.com");
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/session"))
                .header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(json("dewi@example.com", "abcd1234")));

        assertThat(client.send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(403);
    }

    @Test
    void signInStartsANewSessionAndEndsTheOldOne() throws Exception {
        String dewi = session(signUp("dewi@example.com"));
        signUp("ani@example.com");

        String ani = session(send("POST", "/api/session", json("ani@example.com", "abcd1234"), dewi));

        assertThat(ani).isNotEqualTo(dewi);
        assertThat(send("GET", "/api/account", null, dewi).statusCode()).isEqualTo(401);
        // a later ticket ties a phone to the session row: Ani must not inherit Dewi's
        assertThat(db.sql("SELECT principal_name FROM spring_session").query(String.class).list())
                .containsExactlyInAnyOrder("2", "2");
    }

    @Test
    void aSessionIsKeptInTheDatabaseFor400DaysAfterTheLastVisit() throws Exception {
        String session = session(signUp("dewi@example.com"));
        assertThat(db.sql("SELECT max_inactive_interval FROM spring_session WHERE principal_name = '1'")
                .query(Integer.class).single()).isEqualTo(400 * 24 * 60 * 60);

        var visit = send("GET", "/api/account", null, session);

        // the cookie is sent again, so it too lasts 400 days from this visit
        assertThat(setCookie(visit)).startsWith(session + ";")
                .contains("Max-Age=34560000").contains("HttpOnly").contains("SameSite=Lax");

        db.sql("UPDATE spring_session SET last_access_time = 0, expiry_time = 0").update();
        assertThat(send("GET", "/api/account", null, session).statusCode()).isEqualTo(401);
    }
}
