package app.reminders;

import static app.reminders.TestPushKeys.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** The controller behind real security, with a fake in place of the use case. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PhoneControllerTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    @MockitoBean
    PhoneUseCase phones;

    @TestBean
    PasswordEncoder passwords;

    static PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(4);
    }

    private static final String P256DH = TestPushKeys.generate().publicKey();
    private static final String AUTH = text(new byte[16]);
    private static final String ENDPOINT = "https://fcm.googleapis.com/fcm/send/a";
    private static final String BODY = "{\"endpoint\":\"" + ENDPOINT + "\",\"keys\":{\"p256dh\":\"" + P256DH
            + "\",\"auth\":\"" + AUTH + "\"}}";

    private SignedInClient ani;
    private String sessionId;

    @BeforeEach
    void signUp() throws Exception {
        TestPostgres.emptyTables(db);
        ani = SignedInClient.signUp(port, "ani@example.com");
        // the cookie carries the id in base64
        String cookie = ani.sessionCookie().substring("SESSION=".length());
        sessionId = new String(Base64.getDecoder().decode(cookie), StandardCharsets.UTF_8);
    }

    @Test
    void theUseCaseGetsTheSessionIdAndTheCheckedSubscription() throws Exception {
        var response = ani.put("/api/phone", BODY);

        assertThat(response.statusCode()).isEqualTo(204);
        verify(phones).save(eq(sessionId), eq(new PushSubscription(ENDPOINT, P256DH, AUTH)));
    }

    @Test
    void aSessionThatEndedInTheMeantimeIsSignedOut() throws Exception {
        doThrow(new Refusal.SessionEnded()).when(phones).save(anyString(), any());

        var response = ani.put("/api/phone", BODY);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).isEqualTo("{\"error\":\"signed_out\",\"fields\":{}}");
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
        "{};                                 \"endpoint\":\"missing\",\"keys.p256dh\":\"missing\",\"keys.auth\":\"missing\"",
        "{\"endpoint\":\"https://a.example\",\"keys\":{}}; "
                + "\"endpoint\":\"not_valid\",\"keys.p256dh\":\"missing\",\"keys.auth\":\"missing\"",
        "{\"endpoint\":1};                   ''",
        "{\"keys\":\"x\"};                     ''",
        "not json;                           ''",
        "'';                                 ''"
    })
    void invalidInputNeverReachesTheUseCase(String body, String fields) throws Exception {
        var response = ani.put("/api/phone", body);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).startsWith("{\"error\":\"invalid_input\",\"fields\":{");
        for (String field : fields.split(",")) {
            assertThat(response.body()).contains(field);
        }
        verifyNoInteractions(phones);
    }

    @Test
    void withoutASessionOrTheCsrfTokenNothingIsSaved() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/phone"))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(BODY));
        var http = HttpClient.newHttpClient();

        var noToken = http.send(
                request.copy().header("Cookie", ani.sessionCookie()).build(), HttpResponse.BodyHandlers.ofString());
        var signedOut = http.send(
                request.header("Cookie", "XSRF-TOKEN=t").header("X-XSRF-TOKEN", "t").build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(noToken.statusCode()).isEqualTo(403);
        assertThat(signedOut.statusCode()).isEqualTo(401);
        verifyNoInteractions(phones);
    }

    @Test
    void thePushKeyOfTheUseCaseIsReplied() throws Exception {
        when(phones.publicKey()).thenReturn("key-of-the-use-case");

        var response = ani.get("/api/push-key");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"publicKey\":\"key-of-the-use-case\"}");
    }

    @Test
    void anUnexpectedErrorSaysNothingAboutTheCause() throws Exception {
        doThrow(new IllegalStateException("secret cause")).when(phones).save(anyString(), any());
        when(phones.publicKey()).thenThrow(new IllegalStateException("secret cause"));

        for (var response : List.of(ani.put("/api/phone", BODY), ani.get("/api/push-key"))) {
            assertThat(response.statusCode()).isEqualTo(500);
            assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
        }
    }
}
