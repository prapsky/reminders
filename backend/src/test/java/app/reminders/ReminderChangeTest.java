package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.convention.TestBean;

/** GET, PUT and DELETE /api/reminders/{id} from end to end: real security, real PostgreSQL, a clock that stands still. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReminderChangeTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    @TestBean
    Clock clock;

    @TestBean
    PasswordEncoder passwords; // every case creates accounts; PasswordCostTest proves the real cost

    static PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(4);
    }

    static Clock clock() {
        return Clock.fixed(Instant.parse("2027-01-10T01:00:00Z"), ZoneOffset.UTC); // 08:00 in Jakarta
    }

    private static final String STORED = "{\"id\":1,\"title\":\"Pay rent\",\"description\":\"Transfer to owner\","
            + "\"dueAt\":\"2027-01-11T02:00:00Z\"}";
    private static final String NOT_FOUND = "{\"error\":\"not_found\",\"fields\":{}}";
    private static final String CHANGE = """
            {"title":" Pay bills ","description":"Use bank A","date":"2027-01-12","time":"10:30",\
            "timeZone":"Asia/Jakarta"}""";

    private SignedInClient ani; // user 1, owns reminder 1
    private SignedInClient budi; // user 2, owns reminder 2

    @BeforeEach
    void twoUsersWithAReminderEach() throws Exception {
        TestPostgres.emptyTables(db);
        ani = SignedInClient.signUp(port, "ani@example.com");
        budi = SignedInClient.signUp(port, "budi@example.com");
        create(ani, "Pay rent", "Transfer to owner");
        create(budi, "Budi's meeting", "Room 2");
    }

    private void create(SignedInClient user, String title, String description) throws Exception {
        assertThat(user.post("/api/reminders", "{\"title\":\"" + title + "\",\"description\":\"" + description
                + "\",\"date\":\"2027-01-11\",\"time\":\"09:00\",\"timeZone\":\"Asia/Jakarta\"}")
                .statusCode()).isEqualTo(201);
    }

    private String rows() {
        return db.sql("SELECT string_agg(concat_ws('|', id, user_id, title, description, due_at), ';' ORDER BY id)"
                + " FROM reminders").query(String.class).single();
    }

    @Test
    void theOwnerReadsTheReminder() throws Exception {
        var response = ani.get("/api/reminders/1");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(STORED);
    }

    /** Someone else's, none at all, and ids the database cannot hold: nobody can tell them apart. */
    @ParameterizedTest
    @ValueSource(strings = {"2", "3", "0", "-1", "abc", "1.5", "+1", "9223372036854775808", "99999999999999999999"})
    void everyOtherIdIsTheSameNotFound(String id) throws Exception {
        String before = rows();

        var read = ani.get("/api/reminders/" + id);
        var changed = ani.put("/api/reminders/" + id, CHANGE);
        var deleted = ani.delete("/api/reminders/" + id);

        assertThat(read.statusCode()).isEqualTo(404);
        assertThat(read.body()).isEqualTo(NOT_FOUND);
        assertThat(changed.statusCode()).isEqualTo(404);
        assertThat(changed.body()).isEqualTo(NOT_FOUND);
        assertThat(deleted.statusCode()).isEqualTo(404);
        assertThat(deleted.body()).isEqualTo(NOT_FOUND);
        assertThat(rows()).isEqualTo(before);
    }

    @Test
    void theOwnerDeletesTheReminderForGood() throws Exception {
        String budis = budi.get("/api/reminders/2").body();

        var response = ani.delete("/api/reminders/1");

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.body()).isEmpty();
        assertThat(db.sql("SELECT id FROM reminders").query(Long.class).list()).containsExactly(2L);
        assertThat(ani.get("/api/reminders/1").statusCode()).isEqualTo(404);
        var again = ani.delete("/api/reminders/1");
        assertThat(again.statusCode()).isEqualTo(404);
        assertThat(again.body()).isEqualTo(NOT_FOUND);
        assertThat(budi.get("/api/reminders/2").body()).isEqualTo(budis);
    }

    @Test
    void theOwnerReplacesAllFields() throws Exception {
        String budis = budi.get("/api/reminders/2").body();

        var response = ani.put("/api/reminders/1", CHANGE.replace("{", "{\"id\":2,\"userId\":2,"));

        String changed = "{\"id\":1,\"title\":\"Pay bills\",\"description\":\"Use bank A\","
                + "\"dueAt\":\"2027-01-12T03:30:00Z\"}";
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(changed);
        assertThat(ani.get("/api/reminders/1").body()).isEqualTo(changed);
        assertThat(budi.get("/api/reminders/2").body()).isEqualTo(budis);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"description\":\"\",", "\"description\":null,", ""})
    void aMissingOrEmptyDescriptionClearsIt(String description) throws Exception {
        var response = ani.put("/api/reminders/1", CHANGE.replace("\"description\":\"Use bank A\",", description));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"description\":null");
    }

    @Test
    void aPastReminderNeedsANewFutureTime() throws Exception {
        db.sql("UPDATE reminders SET due_at = '2027-01-09T02:00:00Z' WHERE id = 1").update();
        String before = rows();

        var titleOnly = ani.put("/api/reminders/1", """
                {"title":"Pay bills","description":"Transfer to owner","date":"2027-01-09","time":"09:00",\
                "timeZone":"Asia/Jakarta"}""");

        assertThat(titleOnly.statusCode()).isEqualTo(400);
        assertThat(titleOnly.body()).isEqualTo("{\"error\":\"invalid_input\",\"fields\":{\"date\":\"in_past\"}}");
        assertThat(rows()).isEqualTo(before);
        assertThat(ani.put("/api/reminders/1", CHANGE).statusCode()).isEqualTo(200);
    }

    /** The body is checked before the id is looked up, so a 400 says nothing about whose reminder an id is. */
    @ParameterizedTest
    @ValueSource(strings = {"1", "2", "3", "abc"})
    void aWrongBodyIsRefusedTheSameWayForEveryId(String id) throws Exception {
        String before = rows();

        var response = ani.put("/api/reminders/" + id, CHANGE.replace(" Pay bills ", "  "));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_input\",\"fields\":{\"title\":\"missing\"}}");
        assertThat(rows()).isEqualTo(before);
    }

    @Test
    void allNeedASessionAndEveryWriteNeedsTheCsrfToken() throws Exception {
        String before = rows();
        var visitor = new SignedInClient(port, "SESSION=none");

        var noToken = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/reminders/1"))
                        .header("Content-Type", "application/json")
                        .header("Cookie", ani.sessionCookie())
                        .PUT(HttpRequest.BodyPublishers.ofString(CHANGE))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        var deleteWithoutToken = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/reminders/1"))
                        .header("Cookie", ani.sessionCookie())
                        .DELETE()
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(visitor.get("/api/reminders/1").statusCode()).isEqualTo(401);
        assertThat(visitor.put("/api/reminders/1", CHANGE).statusCode()).isEqualTo(401);
        assertThat(visitor.delete("/api/reminders/1").statusCode()).isEqualTo(401);
        assertThat(noToken.statusCode()).isEqualTo(403);
        assertThat(deleteWithoutToken.statusCode()).isEqualTo(403);
        assertThat(rows()).isEqualTo(before);
    }
}
