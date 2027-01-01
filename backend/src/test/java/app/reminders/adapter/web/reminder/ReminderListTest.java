package app.reminders.adapter.web.reminder;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.support.SignedInClient;
import app.reminders.support.TestPostgres;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReminderListTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    private SignedInClient ani;

    @BeforeEach
    void signUp() throws Exception {
        TestPostgres.emptyTables(db);
        ani = SignedInClient.signUp(port, "ani@example.com");
    }

    private void insert(long userId, String title, String description, String dueAt) {
        db.sql("""
                INSERT INTO reminders (user_id, title, description, due_at)
                VALUES (:userId, :title, :description, CAST(:dueAt AS timestamptz))
                """)
                .param("userId", userId)
                .param("title", title)
                .param("description", description)
                .param("dueAt", dueAt)
                .update();
    }

    @Test
    void theEarliestComesFirstAlsoWhenItIsAlreadyDue() throws Exception {
        insert(1, "Dentist", null, "2027-01-15T03:00:00Z");
        insert(1, "Pay rent", "Before noon", "2020-01-11T09:00:00+07:00");
        insert(1, "Call Mum", null, "2027-01-11T11:00:00Z");

        var response = ani.get("/api/reminders");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"data\":["
                + "{\"id\":2,\"title\":\"Pay rent\",\"description\":\"Before noon\",\"dueAt\":\"2020-01-11T02:00:00Z\"},"
                + "{\"id\":3,\"title\":\"Call Mum\",\"description\":null,\"dueAt\":\"2027-01-11T11:00:00Z\"},"
                + "{\"id\":1,\"title\":\"Dentist\",\"description\":null,\"dueAt\":\"2027-01-15T03:00:00Z\"}"
                + "],\"meta\":{\"total\":3,\"limit\":100,\"offset\":0}}");
    }

    @Test
    void anotherUsersRemindersAreNeitherListedNorCounted() throws Exception {
        SignedInClient.signUp(port, "budi@example.com");
        insert(2, "Budi's meeting", null, "2027-01-11T02:00:00Z");
        insert(1, "Pay rent", null, "2027-01-12T02:00:00Z");

        var body = ani.get("/api/reminders").body();

        assertThat(body).contains("Pay rent").contains("\"total\":1").doesNotContain("Budi");
    }

    @Test
    void noRemindersIsAnEmptyList() throws Exception {
        assertThat(ani.get("/api/reminders").body())
                .isEqualTo("{\"data\":[],\"meta\":{\"total\":0,\"limit\":100,\"offset\":0}}");
    }

    @Test
    void pagesCutTheSameOrderWithTheIdBreakingTies() throws Exception {
        for (String title : new String[] {"a", "b", "c"}) {
            insert(1, title, null, "2027-01-11T02:00:00Z");
        }

        assertThat(ani.get("/api/reminders?limit=2").body())
                .contains("\"title\":\"a\"", "\"title\":\"b\"", "\"total\":3,\"limit\":2,\"offset\":0")
                .doesNotContain("\"title\":\"c\"");
        assertThat(ani.get("/api/reminders?limit=2&offset=2").body())
                .contains("\"title\":\"c\"", "\"total\":3,\"limit\":2,\"offset\":2")
                .doesNotContain("\"title\":\"a\"", "\"title\":\"b\"");
        assertThat(ani.get("/api/reminders?offset=3").body())
                .isEqualTo("{\"data\":[],\"meta\":{\"total\":3,\"limit\":100,\"offset\":3}}");
    }

    @Test
    void anInvalidPageIsRefusedWithBothFieldsNamed() throws Exception {
        var response = ani.get("/api/reminders?limit=101&offset=-1");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo(
                "{\"error\":\"invalid_input\",\"fields\":{\"limit\":\"not_valid\",\"offset\":\"not_valid\"}}");
    }

    @Test
    void theListIsClosedWhenSignedOut() throws Exception {
        var response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/reminders")).build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).isEqualTo("{\"error\":\"signed_out\",\"fields\":{}}");
    }
}
