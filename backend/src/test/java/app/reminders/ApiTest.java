package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.net.http.HttpRequest.BodyPublishers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiTest {
    @LocalServerPort
    int port;

    private final HttpClient client = HttpClient.newHttpClient();

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void healthIsPublic() throws Exception {
        var response = send(request("/api/health"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"status\":\"ok\"}");
    }

    private static final String SIGNED_OUT = "{\"error\":\"signed_out\",\"fields\":{}}";
    private static final String FORBIDDEN = "{\"error\":\"forbidden\",\"fields\":{}}";

    private static String xsrfToken(HttpResponse<String> response) {
        return response.headers().allValues("set-cookie").stream()
                .filter(c -> c.startsWith("XSRF-TOKEN="))
                .map(c -> c.substring("XSRF-TOKEN=".length(), c.indexOf(';')))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no XSRF-TOKEN cookie: " + response.headers().map()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api", "/api/nope", "/api/account", "/api/reminders/1", "/api/health/x"})
    void unknownApiPathIsClosedWhenSignedOut(String path) throws Exception {
        var response = send(request(path).header("Accept", "text/html"));

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).isEqualTo(SIGNED_OUT);
        assertThat(response.headers().firstValue("content-type")).hasValue("application/json");
        assertThat(xsrfToken(response)).isNotBlank();
        assertThat(response.headers().allValues("set-cookie")).noneMatch(c -> c.startsWith("JSESSIONID"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "DELETE"})
    void writeWithoutCsrfTokenIsForbidden(String method) throws Exception {
        var response = send(request("/api/nope").method(method, BodyPublishers.noBody()));

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).isEqualTo(FORBIDDEN);
    }

    @Test
    void writeWithTheCookieTokenInTheHeaderPassesCsrf() throws Exception {
        String token = xsrfToken(send(request("/api/account")));

        var response = send(request("/api/nope")
                .header("Cookie", "XSRF-TOKEN=" + token)
                .header("X-XSRF-TOKEN", token)
                .POST(BodyPublishers.noBody()));

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).isEqualTo(SIGNED_OUT);
    }

    @Test
    void logoutPageOfTheFrameworkIsOff() throws Exception {
        String token = xsrfToken(send(request("/api/account")));

        var response = send(request("/logout")
                .header("Cookie", "XSRF-TOKEN=" + token)
                .header("X-XSRF-TOKEN", token)
                .POST(BodyPublishers.noBody()));

        assertThat(response.statusCode()).isEqualTo(404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/health", "/api/nope", "/nope"})
    void securityHeadersAreSent(String path) throws Exception {
        var headers = send(request(path)).headers();

        assertThat(headers.firstValue("content-security-policy"))
                .hasValue("default-src 'self'; base-uri 'none'; object-src 'none'; form-action 'self'; frame-ancestors 'none'");
        assertThat(headers.firstValue("x-content-type-options")).hasValue("nosniff");
        assertThat(headers.firstValue("x-frame-options")).hasValue("DENY");
        assertThat(headers.firstValue("referrer-policy")).hasValue("no-referrer");
    }

    @Test
    void unknownPublicPathIsNotFound() throws Exception {
        var response = send(request("/nope"));

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("{\"error\":\"not_found\",\"fields\":{}}");
    }

    @Test
    void unexpectedErrorSaysNothingAboutTheCause() throws Exception {
        var response = send(request("/test/boom"));

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
    }

    @Test
    void pathTheFirewallRejectsHasTheErrorBody() throws Exception {
        var response = send(request("/api/a;b"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_input\",\"fields\":{}}");
    }

    private static final String TOO_LARGE = "{\"error\":\"too_large\",\"fields\":{}}";

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void bodyOver64KilobytesIsTooLarge(boolean chunked) throws Exception {
        byte[] body = new byte[64 * 1024 + 1];
        var publisher = chunked // a stream has no Content-Length
                ? BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body))
                : BodyPublishers.ofByteArray(body);

        var response = send(request("/api/nope").POST(publisher));

        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(response.body()).isEqualTo(TOO_LARGE);
        assertThat(response.headers().firstValue("content-security-policy")).isPresent();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void bodyOf64KilobytesReachesTheHandlerWhole(boolean chunked) throws Exception {
        byte[] body = "a".repeat(64 * 1024).getBytes(StandardCharsets.US_ASCII);
        var publisher = chunked
                ? BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body))
                : BodyPublishers.ofByteArray(body);
        String token = xsrfToken(send(request("/api/account")));

        var response = send(request("/test/length")
                .header("Cookie", "XSRF-TOKEN=" + token)
                .header("X-XSRF-TOKEN", token)
                .header("Content-Type", "text/plain")
                .POST(publisher));

        assertThat(response.body()).isEqualTo("65536");
    }

    @TestConfiguration
    static class Boom {
        @RestController
        static class BoomController {
            @GetMapping("/test/boom")
            String boom() {
                throw new IllegalStateException("secret cause");
            }

            @PostMapping("/test/length")
            int length(@RequestBody String body) {
                return body.length();
            }
        }
    }
}
