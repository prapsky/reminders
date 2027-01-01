package app.reminders.adapter.web.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.reminders.application.account.AccountUseCase;
import app.reminders.domain.Refusal;
import app.reminders.domain.account.Credentials;
import app.reminders.support.SignedInClient;
import app.reminders.support.TestPostgres;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AccountControllerTest {
    private static final String TOKEN = "3f1c9a52-6f0e-4a4e-9d55-2f4b8f7d0c11";

    @LocalServerPort
    int port;

    @MockitoBean
    AccountUseCase accounts;

    @Autowired
    JdbcClient db;

    @BeforeEach
    void userSeven() {
        TestPostgres.emptyTables(db);
        db.sql("INSERT INTO users (id, email, password_hash) OVERRIDING SYSTEM VALUE VALUES (7, 'seven@example.com', 'x')")
                .update();
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request() {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/account"));
    }

    private HttpResponse<String> signUp(String body) throws Exception {
        return send(request()
                .header("Content-Type", "application/json")
                .header("Cookie", "XSRF-TOKEN=" + TOKEN)
                .header("X-XSRF-TOKEN", TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private static final String VALID = "{\"email\":\" Dewi@example.com \",\"password\":\" abcd1234 \"}";

    @Test
    void theUseCaseGetsTheStrippedEmailAndThePasswordAsSent() throws Exception {
        when(accounts.signUp(any(), any())).thenReturn(7L);

        var response = signUp(VALID);

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).isEqualTo("{\"email\":\"Dewi@example.com\"}");
        verify(accounts).signUp(new Credentials("Dewi@example.com", " abcd1234 "), "127.0.0.1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}", "{\"email\":\"dewi\",\"password\":\"abcd1234\"}",
        "{\"email\":\"dewi@example.com\",\"password\":\"short\"}", "{\"email\":1}", "not json"
    })
    void invalidInputNeverReachesTheUseCase(String body) throws Exception {
        var response = signUp(body);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).startsWith("{\"error\":\"invalid_input\",");
        verifyNoInteractions(accounts);
    }

    @Test
    void aTakenEmailIsAConflict() throws Exception {
        when(accounts.signUp(any(), any())).thenThrow(new Refusal.EmailTaken());

        var response = signUp(VALID);

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).isEqualTo("{\"error\":\"email_taken\",\"fields\":{}}");
    }

    @Test
    void theAccountIsAskedForWithTheUserOfTheSession() throws Exception {
        when(accounts.signUp(any(), any())).thenReturn(7L);
        var dewi = SignedInClient.signUp(port, "dewi@example.com");
        when(accounts.email(7)).thenReturn("dewi@example.com");

        var response = dewi.get("/api/account?userId=2");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"email\":\"dewi@example.com\"}");
        verify(accounts).email(7);
    }

    @Test
    void anAccountThatIsGoneIsSignedOutAndAnErrorSaysNothingAboutTheCause() throws Exception {
        when(accounts.signUp(any(), any())).thenReturn(7L);
        var dewi = SignedInClient.signUp(port, "dewi@example.com");
        when(accounts.email(anyLong()))
                .thenThrow(new Refusal.SessionEnded())
                .thenThrow(new IllegalStateException("secret cause"));

        var gone = dewi.get("/api/account");
        var failed = dewi.get("/api/account");

        assertThat(gone.statusCode()).isEqualTo(401);
        assertThat(gone.body()).isEqualTo("{\"error\":\"signed_out\",\"fields\":{}}");
        assertThat(failed.statusCode()).isEqualTo(500);
        assertThat(failed.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
    }

    @Test
    void theAccountOfTheSessionIsTheOneDeleted() throws Exception {
        when(accounts.signUp(any(), any())).thenReturn(7L);
        var dewi = SignedInClient.signUp(port, "dewi@example.com");

        assertThat(dewi.delete("/api/account?userId=2").statusCode()).isEqualTo(204);

        verify(accounts).delete(7);
    }

    @Test
    void aDeletionWithoutASessionOrACsrfTokenReachesNothing() throws Exception {
        clearInvocations(accounts);
        var signedOut = send(request()
                .header("Cookie", "XSRF-TOKEN=" + TOKEN)
                .header("X-XSRF-TOKEN", TOKEN)
                .DELETE());

        assertThat(signedOut.statusCode()).isEqualTo(401);
        assertThat(send(request().DELETE()).statusCode()).isEqualTo(403);
        verifyNoInteractions(accounts);
    }

    @Test
    void withoutASessionNothingIsAsked() throws Exception {
        clearInvocations(accounts);

        assertThat(send(request()).statusCode()).isEqualTo(401);
        verifyNoInteractions(accounts);
    }
}
