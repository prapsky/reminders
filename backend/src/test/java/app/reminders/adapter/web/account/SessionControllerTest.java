package app.reminders.adapter.web.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.reminders.application.account.SignInUseCase;
import app.reminders.domain.Refusal;
import app.reminders.domain.account.Credentials;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SessionControllerTest {
    private static final String TOKEN = "3f1c9a52-6f0e-4a4e-9d55-2f4b8f7d0c11";

    @LocalServerPort
    int port;

    @MockitoBean
    SignInUseCase signIns;

    private HttpResponse<String> signIn(String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/session"))
                .header("Content-Type", "application/json")
                .header("Cookie", "XSRF-TOKEN=" + TOKEN)
                .header("X-XSRF-TOKEN", TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static final String VALID = "{\"email\":\" Dewi@example.com \",\"password\":\"short\"}";

    @Test
    void theUseCaseGetsTheCredentialsAndTheAddressAndATooShortPasswordIsOnlyWrong() throws Exception {
        when(signIns.check(any(), anyString()))
                .thenReturn(new SignInUseCase.SignedInUser(7, "dewi@example.com", 0));

        var response = signIn(VALID);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"email\":\"dewi@example.com\"}");
        verify(signIns).check(new Credentials("Dewi@example.com", "short"), "127.0.0.1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}", "{\"email\":\"dewi\",\"password\":\"abcd1234\"}", "{\"email\":\"dewi@example.com\"}", "not json"
    })
    void invalidInputNeverReachesTheUseCase(String body) throws Exception {
        var response = signIn(body);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).startsWith("{\"error\":\"invalid_input\",");
        verifyNoInteractions(signIns);
    }

    @Test
    void wrongCredentialsAre401() throws Exception {
        when(signIns.check(any(), anyString())).thenThrow(new Refusal.WrongCredentials());

        var response = signIn(VALID);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).isEqualTo("{\"error\":\"wrong_credentials\",\"fields\":{}}");
    }

    @Test
    void tooManyAttemptsSayTheWaitInWholeSecondsRoundedUp() throws Exception {
        when(signIns.check(any(), anyString()))
                .thenThrow(new Refusal.TooManyAttempts(Duration.ofMillis(1500)));

        var response = signIn(VALID);

        assertThat(response.statusCode()).isEqualTo(429);
        assertThat(response.body()).isEqualTo("{\"error\":\"too_many_attempts\",\"fields\":{}}");
        assertThat(response.headers().firstValue("retry-after")).hasValue("2");
    }

    @Test
    void anUnexpectedErrorSaysNothingAboutTheCause() throws Exception {
        when(signIns.check(any(), anyString())).thenThrow(new IllegalStateException("secret cause"));

        var response = signIn(VALID);

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
    }
}
