package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequestEvent;
import jakarta.servlet.ServletRequestListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.net.http.HttpRequest.BodyPublishers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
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
        assertThat(response.headers().allValues("set-cookie")).noneMatch(c -> c.startsWith("SESSION="));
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
    void anUnexpectedErrorIsLoggedOnceWithItsRouteAndWithoutItsMessage(CapturedOutput output) throws Exception {
        send(request("/test/boom/private-part"));

        assertThat(output.getAll().lines().filter(line -> line.contains("ERROR")))
                .singleElement().asString()
                .contains("GET /test/boom/{name}", "IllegalStateException", "ApiTest");
        assertThat(output.getAll()).doesNotContain("private-part", "secret cause");
    }

    @Test
    void anErrorBeforeAControllerIsChosenIsLoggedOnceToo(CapturedOutput output) throws Exception {
        var response = send(request("/test/filter-boom"));

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
        assertThat(output.getAll().lines().filter(line -> line.contains("ERROR")))
                .singleElement().asString()
                .contains("GET (no route)", "IllegalStateException");
        assertThat(output.getAll()).doesNotContain("secret cause");
    }

    @Test
    void anUnknownApiPathStaysJsonForASignedInBrowser() throws Exception {
        String token = xsrfToken(send(request("/api/account")));
        var account = send(request("/api/account")
                .header("Cookie", "XSRF-TOKEN=" + token)
                .header("X-XSRF-TOKEN", token)
                .header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(
                        "{\"email\":\"page-visit@example.com\",\"password\":\"long enough\"}")));
        String session = account.headers().allValues("set-cookie").stream()
                .filter(c -> c.startsWith("SESSION="))
                .findFirst()
                .orElseThrow()
                .split(";")[0];

        var response = send(request("/api/nope").header("Cookie", session).header("Accept", "text/html"));

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("{\"error\":\"not_found\",\"fields\":{}}");
    }

    @Test
    void anUnexpectedErrorStaysJsonForABrowser() throws Exception {
        var response = send(request("/test/boom").header("Accept", "text/html"));

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/test/begun-boom", "/test/begun-json"})
    void aFailureAfterTheResponseBeganCutsItOffAndIsLoggedOnce(String path, CapturedOutput output) throws Exception {
        Boom.ended.drainPermits();
        assertThatThrownBy(() -> send(request(path))).isInstanceOf(IOException.class);

        awaitTheEndOfTheRequest();
        assertThat(output.getAll().lines().filter(line -> line.contains("ERROR")))
                .singleElement().asString()
                .contains("GET " + path, "IllegalStateException");
        assertThat(output.getAll()).doesNotContain("secret cause");
    }

    // the request line and headers, then the client goes away
    private Socket open(String head) throws IOException {
        var socket = new Socket("localhost", port);
        socket.getOutputStream().write((head + "Host: localhost\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        return socket;
    }

    private static void awaitTheEndOfTheRequest() throws InterruptedException {
        assertThat(Boom.ended.tryAcquire(10, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void aConnectionDroppedWhileTheBodyArrivesIsNotAnError(CapturedOutput output) throws Exception {
        Boom.ended.drainPermits();
        try (var socket = open("POST /test/length HTTP/1.1\r\nContent-Length: 100\r\n")) {
            socket.getOutputStream().write("only a part".getBytes(StandardCharsets.US_ASCII));
        }

        awaitTheEndOfTheRequest();
        assertThat(output.getAll()).doesNotContain(" ERROR ", " WARN ");
    }

    // written by the controller, and by Spring's JSON writer: the two report a lost client differently
    @ParameterizedTest
    @ValueSource(strings = {"/test/endless", "/test/endless-json"})
    void aConnectionDroppedWhileTheResponseLeavesIsNotAnError(String path, CapturedOutput output) throws Exception {
        Boom.ended.drainPermits();
        try (var socket = open("GET " + path + " HTTP/1.1\r\n")) {
            socket.getInputStream().readNBytes(100);
            socket.setSoLinger(true, 0); // a reset, as from a phone that lost its network
        }

        awaitTheEndOfTheRequest();
        assertThat(output.getAll()).doesNotContain(" ERROR ", " WARN ");
    }

    // "broken pipe" alone does not say whose connection broke
    @Test
    void aBrokenPipeToTheDatabaseIsStillAnError(CapturedOutput output) throws Exception {
        var response = send(request("/test/database-pipe"));

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(output.getAll().lines().filter(line -> line.contains("ERROR")))
                .singleElement().asString()
                .contains("CannotCreateTransactionException");
    }

    @Test
    void pathTheFirewallRejectsHasTheErrorBody() throws Exception {
        var response = send(request("/api/a;b"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_input\",\"fields\":{}}");
    }

    private static final String MULTIPART = "--x\r\nContent-Disposition: form-data; name=\"email\"\r\n\r\na\r\n--x--\r\n";

    // without a boundary the container cannot read it; with one it is still no upload this app takes
    @ParameterizedTest
    @ValueSource(strings = {"multipart/form-data", "multipart/form-data; boundary=x", "multipart/mixed"})
    void aMultipartRequestGetsTheJsonError(String type, CapturedOutput output) throws Exception {
        String token = xsrfToken(send(request("/api/account")));
        java.util.function.Function<String, HttpRequest.Builder> multipart = path -> request(path)
                .header("Content-Type", type)
                .header("Cookie", "XSRF-TOKEN=" + token)
                .header("X-XSRF-TOKEN", token);
        String unsupported = "415 {\"error\":\"invalid_input\",\"fields\":{}}";

        for (String path : List.of("/api/account", "/api/session", "/api/password-reset-requests")) {
            var response = send(multipart.apply(path).POST(BodyPublishers.ofString(MULTIPART)));
            assertThat(response.statusCode() + " " + response.body()).as(path).isEqualTo(unsupported);
        }
        // an endpoint that reads no body
        var health = send(multipart.apply("/api/health"));
        assertThat(health.statusCode() + " " + health.body()).isEqualTo(unsupported);
        // what refuses earlier still does
        var signedOut = send(multipart.apply("/api/account").DELETE());
        assertThat(signedOut.statusCode() + " " + signedOut.body()).isEqualTo("401 " + SIGNED_OUT);
        var noToken = send(request("/api/session").header("Content-Type", type)
                .POST(BodyPublishers.ofString(MULTIPART)));
        assertThat(noToken.statusCode() + " " + noToken.body()).isEqualTo("403 " + FORBIDDEN);
        assertThat(output.getAll()).doesNotContain(" ERROR ", "\tat ");
    }

    // it fails on the request, and again on the way to the error reply
    @Test
    void aFilterThatAlsoFailsBeforeTheErrorReplyStillGivesTheJsonError(CapturedOutput output) throws Exception {
        var response = send(request("/test/filter-boom-twice"));

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.headers().firstValue("content-type")).hasValue("application/json");
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
        assertThat(output.getAll().lines().filter(line -> line.contains("ERROR"))).hasSize(1);
        assertThat(output.getAll()).doesNotContain("secret cause", "\tat ");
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
        static final Semaphore ended = new Semaphore(0);

        @Bean
        ServletRequestListener requestEnd() {
            return new ServletRequestListener() {
                @Override
                public void requestDestroyed(ServletRequestEvent event) {
                    if (((HttpServletRequest) event.getServletRequest()).getRequestURI().startsWith("/test/")) {
                        ended.release();
                    }
                }
            };
        }

        @Bean
        Filter failingFilter() {
            return (request, response, chain) -> {
                if (((HttpServletRequest) request).getRequestURI().equals("/test/filter-boom")) {
                    throw new IllegalStateException("secret cause");
                }
                if (((HttpServletRequest) request).getRequestURI().equals("/test/database-pipe")) {
                    throw new CannotCreateTransactionException("secret cause", new IOException("Broken pipe"));
                }
                chain.doFilter(request, response);
            };
        }

        @Bean
        OncePerRequestFilter failingOnTheErrorDispatchToo() {
            return new OncePerRequestFilter() {
                @Override
                protected boolean shouldNotFilterErrorDispatch() {
                    return false;
                }

                @Override
                protected void doFilterInternal(
                        HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                        throws ServletException, IOException {
                    Object failed = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
                    if ("/test/filter-boom-twice".equals(failed == null ? request.getRequestURI() : failed)) {
                        throw new IllegalStateException("secret cause");
                    }
                    chain.doFilter(request, response);
                }
            };
        }

        @RestController
        static class BoomController {
            @GetMapping("/test/boom")
            String boom() {
                throw new IllegalStateException("secret cause");
            }

            @GetMapping("/test/boom/{name}")
            String boom(@PathVariable String name) {
                throw new IllegalStateException("secret cause " + name);
            }

            @GetMapping("/test/begun-boom")
            void begunBoom(HttpServletResponse response) throws IOException {
                response.getWriter().write("the first part");
                response.flushBuffer();
                throw new IllegalStateException("secret cause");
            }

            // the JSON writer fails after more than a buffer has left
            @GetMapping("/test/begun-json")
            List<Object> begunJson() {
                return List.of("a".repeat(100_000), new Object() {
                    public String getValue() {
                        throw new IllegalStateException("secret cause");
                    }
                });
            }

            @GetMapping("/test/endless")
            void endless(HttpServletResponse response) throws IOException {
                byte[] part = new byte[8192];
                for (int i = 0; i < 100_000; i++) {
                    response.getOutputStream().write(part);
                }
            }

            @GetMapping("/test/endless-json")
            List<String> endlessJson() {
                return Collections.nCopies(100_000, "a".repeat(8192));
            }

            @PostMapping("/test/length")
            int length(@RequestBody String body) {
                return body.length();
            }
        }
    }
}
