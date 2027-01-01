package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;

// The real site is not there in a backend-only build, so a stand-in takes its place.
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.web.resources.static-locations=classpath:/stand-in-site/")
class PagesTest {
    @LocalServerPort
    int port;

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path) throws Exception {
        return send(request(path));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/", "/sign-in", "/sign-up", "/forgot-password", "/reset-password", "/reminders/new", "/reminders/42"
    })
    void pagePathAnswersWithTheSite(String path) throws Exception {
        var response = get(path);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("content-type").orElse("")).startsWith("text/html");
        assertThat(response.body()).contains("<title>stand-in site</title>");
    }

    // what a browser sends when it opens an address
    private static final String AS_PAGE = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8";

    @ParameterizedTest
    @ValueSource(strings = {"/nope", "/sign-in/x", "/reminders", "/reminders/abc", "/reminders/42/x", "/error"})
    void unknownAddressOpenedAsAPageGetsTheSiteWithStatus404(String path) throws Exception {
        var response = send(request(path).header("Accept", AS_PAGE));

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.headers().firstValue("content-type").orElse("")).startsWith("text/html");
        assertThat(response.body()).contains("<title>stand-in site</title>");
        assertThat(response.headers().firstValue("content-security-policy")).isPresent();
        assertThat(response.headers().firstValue("x-content-type-options")).hasValue("nosniff");
        assertThat(response.headers().firstValue("x-frame-options")).hasValue("DENY");
        assertThat(response.headers().firstValue("referrer-policy")).hasValue("no-referrer");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/assets/x.js", "/missing.png"})
    void missingFileStaysJsonAlsoWhenOpenedAsAPage(String path) throws Exception {
        var response = send(request(path).header("Accept", AS_PAGE));

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("{\"error\":\"not_found\",\"fields\":{}}");
    }

    // base64 of a NUL character, which the database refuses, and of text that is no session id
    @ParameterizedTest
    @ValueSource(strings = {"AA==", "bm90LWFuLWlk"})
    @ExtendWith(OutputCaptureExtension.class)
    void aSessionCookieThatCannotBeASessionIdIsNoSession(String value, CapturedOutput output) throws Exception {
        var account = send(request("/api/account").header("Cookie", "SESSION=" + value));
        var page = send(request("/").header("Cookie", "SESSION=" + value).header("Accept", AS_PAGE));

        assertThat(account.statusCode()).isEqualTo(401);
        assertThat(account.body()).isEqualTo("{\"error\":\"signed_out\",\"fields\":{}}");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("<title>stand-in site</title>");
        assertThat(output.getAll()).doesNotContain(" ERROR ", "\tat ");
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "DELETE"})
    void otherMethodsStayJson(String method) throws Exception {
        String token = "11111111-1111-1111-1111-111111111111";
        var refused = send(request("/nope").header("Accept", AS_PAGE).method(method, BodyPublishers.noBody()));
        var let = send(request("/nope")
                .header("Accept", AS_PAGE)
                .header("Cookie", "XSRF-TOKEN=" + token)
                .header("X-XSRF-TOKEN", token)
                .method(method, BodyPublishers.noBody()));

        assertThat(refused.body()).isEqualTo("{\"error\":\"forbidden\",\"fields\":{}}");
        assertThat(let.statusCode()).isBetween(404, 405);
        assertThat(let.body()).startsWith("{\"error\":");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/nope", "/%61pi/nope", "/a;b"})
    void otherRefusalsStayJson(String path) throws Exception {
        var response = send(request(path).header("Accept", AS_PAGE));

        assertThat(response.statusCode()).isIn(400, 401);
        assertThat(response.body()).startsWith("{\"error\":");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/sign-in/x", "/reminders", "/reminders/abc", "/reminders/42/x", "/assets/missing.js"})
    void anyOtherPathIsNotFound(String path) throws Exception {
        var response = get(path);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("{\"error\":\"not_found\",\"fields\":{}}");
    }
}
