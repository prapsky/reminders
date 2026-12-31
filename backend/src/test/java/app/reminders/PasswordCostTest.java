package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** The application's own encoder: bcrypt of cost 12, and an unknown email costs the same as a wrong password. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PasswordCostTest {
    private static final String TOKEN = "3f1c9a52-6f0e-4a4e-9d55-2f4b8f7d0c11";

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    @MockitoSpyBean
    PasswordEncoder passwords;

    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void emptyTables() {
        TestPostgres.emptyTables(db);
    }

    private int post(String path, String email, String password) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("Cookie", "XSRF-TOKEN=" + TOKEN)
                .header("X-XSRF-TOKEN", TOKEN)
                .POST(BodyPublishers.ofString("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
        return client.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test
    void anUnknownEmailIsCheckedAgainstAHashOfTheSameCost() throws Exception {
        assertThat(post("/api/account", "dewi@example.com", "abcd1234")).isEqualTo(201);
        assertThat(db.sql("SELECT password_hash FROM users").query(String.class).single()).startsWith("$2a$12$");
        Mockito.clearInvocations(passwords);

        assertThat(post("/api/session", "dewi@example.com", "wrong-password")).isEqualTo(401);
        assertThat(post("/api/session", "nobody@example.com", "wrong-password")).isEqualTo(401);

        var hashes = ArgumentCaptor.forClass(String.class);
        verify(passwords, Mockito.times(2)).matches(any(), hashes.capture());
        assertThat(hashes.getAllValues()).allSatisfy(hash -> assertThat(hash).startsWith("$2a$12$"));
    }
}
