package app.reminders.adapter.web.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import app.reminders.application.account.PasswordResetUseCase;
import app.reminders.domain.Refusal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PasswordResetControllerTest {
    private static final String TOKEN = "3f1c9a52-6f0e-4a4e-9d55-2f4b8f7d0c11";
    private static final String REQUESTS = "/api/password-reset-requests";
    private static final String RESETS = "/api/password-resets";

    @LocalServerPort
    int port;

    @MockitoBean
    PasswordResetUseCase resets;

    private HttpResponse<String> post(String path, String json) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("Cookie", "XSRF-TOKEN=" + TOKEN)
                .header("X-XSRF-TOKEN", TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void aRequestForALinkPassesTheStrippedEmailAndTheAddress() throws Exception {
        var response = post(REQUESTS, "{\"email\":\"\u00a0 Dewi@example.com\u3000\"}");

        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(response.body()).isEqualTo("{}");
        verify(resets).requestLink("Dewi@example.com", "127.0.0.1");
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
        "{};                    missing",
        "{\"email\":null};      missing",
        "{\"email\":\"  \"};    missing",
        "{\"email\":\"dewi\"};  not_valid"
    })
    void aMalformedAddressIsNamed(String body, String code) throws Exception {
        var response = post(REQUESTS, body);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body())
                .isEqualTo("{\"error\":\"invalid_input\",\"fields\":{\"email\":\"" + code + "\"}}");
        verifyNoInteractions(resets);
    }

    @Test
    void aResetPassesTheTokenAndThePasswordAsTyped() throws Exception {
        var response = post(RESETS, "{\"token\":\"abc\",\"password\":\" new pass \"}");

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.body()).isEmpty();
        verify(resets).reset("abc", " new pass ");
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
        "{};                                              \"token\":\"missing\",\"password\":\"missing\"",
        "{\"token\":\"\",\"password\":\"abcd1234\"};      \"token\":\"missing\"",
        "{\"token\":\"abc\",\"password\":\"short\"};      \"password\":\"too_short\""
    })
    void invalidFieldsAreNamedAndTheLinkIsNotLookedAt(String body, String fields) throws Exception {
        var response = post(RESETS, body);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_input\",\"fields\":{" + fields + "}}");
        verifyNoInteractions(resets);
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {"/api/password-reset-requests; {\"email\":7}",
        "/api/password-resets; not json"})
    void aBodyThatCannotBeReadIsInvalid(String path, String body) throws Exception {
        assertThat(post(path, body).statusCode()).isEqualTo(400);
        verifyNoInteractions(resets);
    }

    @Test
    void aLinkThatDoesNotWorkHasItsOwnCode() throws Exception {
        doThrow(new Refusal.LinkNotValid()).when(resets).reset("abc", "abcd1234");

        var response = post(RESETS, "{\"token\":\"abc\",\"password\":\"abcd1234\"}");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"link_not_valid\",\"fields\":{}}");
    }
}
