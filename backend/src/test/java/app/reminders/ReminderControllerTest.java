package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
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

/** The controller behind real security, with a fake in place of the list service. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReminderControllerTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    @MockitoBean
    ReminderListService service;

    @MockitoBean
    ReminderRepository repository;

    @TestBean
    PasswordEncoder passwords; // every case creates an account; PasswordCostTest proves the real cost

    static PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(4);
    }

    private SignedInClient ani; // user 1

    @BeforeEach
    void signUp() throws Exception {
        TestPostgres.emptyTables(db);
        ani = SignedInClient.signUp(port, "ani@example.com");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
        "-,               100, 0",
        "?limit=&offset=, 100, 0",
        "?limit=1,        1,   0",
        "?limit=100&offset=999999999, 100, 999999999"
    })
    void theServiceGetsTheUserOfTheSessionAndTheTypedPage(String query, int limit, int offset) throws Exception {
        var paging = new Paging(limit, offset);
        when(service.list(1, paging)).thenReturn(new ReminderListService.ReminderPage(List.of(), 0, paging));

        var response = ani.get("/api/reminders" + (query == null ? "" : query));

        assertThat(response.statusCode()).isEqualTo(200);
        verify(service).list(1, paging);
    }

    @Test
    void theReplyShowsWhatTheServiceUsedNotWhatWasAsked() throws Exception {
        when(service.list(anyLong(), any())).thenReturn(new ReminderListService.ReminderPage(
                List.of(new Reminder(9, "Pay rent", null, Instant.parse("2027-01-11T02:00:00Z"))),
                8,
                new Paging(5, 3)));

        assertThat(ani.get("/api/reminders?limit=50&userId=2").body()).isEqualTo(
                "{\"data\":[{\"id\":9,\"title\":\"Pay rent\",\"description\":null,\"dueAt\":\"2027-01-11T02:00:00Z\"}],"
                        + "\"meta\":{\"total\":8,\"limit\":5,\"offset\":3}}");
        verify(service).list(1, new Paging(50, 0));
    }

    @ParameterizedTest
    @CsvSource({
        "limit=0, limit",
        "limit=101, limit",
        "limit=abc, limit",
        "limit=-1, limit",
        "limit=%2B5, limit",
        "limit=1.5, limit",
        "limit=9999999999, limit",
        "limit=1&limit=2, limit",
        "offset=-1, offset",
        "offset=abc, offset",
        "offset=9999999999, offset"
    })
    void anInvalidParameterIsNamedAndReachesNothing(String query, String field) throws Exception {
        var response = ani.get("/api/reminders?" + query);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body())
                .isEqualTo("{\"error\":\"invalid_input\",\"fields\":{\"" + field + "\":\"not_valid\"}}");
        verifyNoInteractions(service);
    }

    @Test
    void anUnexpectedErrorSaysNothingAboutTheCause() throws Exception {
        when(service.list(anyLong(), any())).thenThrow(new IllegalStateException("secret cause"));

        var response = ani.get("/api/reminders");

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
    }

    private static final String PAY_RENT = """
            {"title":" Pay rent ","description":"","date":"2027-01-11","time":"09:00","timeZone":"Asia/Jakarta"}""";

    @Test
    void theRepositoryGetsTheUserOfTheSessionAndTheTypedInput() throws Exception {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        var input = new ReminderInput("Pay rent", null, due);
        when(repository.create(1, input)).thenReturn(new Reminder(9, "Stored", "as is", due));

        var response = ani.post("/api/reminders", PAY_RENT);

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).isEqualTo(
                "{\"id\":9,\"title\":\"Stored\",\"description\":\"as is\",\"dueAt\":\"2027-01-11T02:00:00Z\"}");
        verify(repository).create(1, input);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "\" Pay rent \" | \"\"           | title",
        "09:00          | 24:00           | time",
        "2027-01-11     | 2020-01-11      | date",
        "Asia/Jakarta   | +07:00          | timeZone"
    })
    void anInvalidFieldIsNamedAndReachesNothing(String valid, String wrong, String field) throws Exception {
        var response = ani.post("/api/reminders", PAY_RENT.replace(valid, wrong));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("\"fields\":{\"" + field + "\":");
        verifyNoInteractions(repository);
    }

    @Test
    void aFailedSaveSaysNothingAboutTheCause() throws Exception {
        when(repository.create(anyLong(), any())).thenThrow(new IllegalStateException("secret cause"));

        var response = ani.post("/api/reminders", PAY_RENT);

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
    }

    @Test
    void oneReminderIsAskedForWithTheUserOfTheSession() throws Exception {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        when(repository.find(1, 9)).thenReturn(Optional.of(new Reminder(9, "Pay rent", null, due)));

        var response = ani.get("/api/reminders/9?userId=2");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(
                "{\"id\":9,\"title\":\"Pay rent\",\"description\":null,\"dueAt\":\"2027-01-11T02:00:00Z\"}");
    }

    @Test
    void aChangeGetsTheUserOfTheSessionTheIdOfThePathAndTheTypedInput() throws Exception {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        var input = new ReminderInput("Pay rent", null, due);
        when(repository.update(1, 9, input)).thenReturn(Optional.of(new Reminder(9, "Stored", "as is", due)));

        var response = ani.put("/api/reminders/9", PAY_RENT);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(
                "{\"id\":9,\"title\":\"Stored\",\"description\":\"as is\",\"dueAt\":\"2027-01-11T02:00:00Z\"}");
    }

    @ParameterizedTest
    @CsvSource({"0", "-1", "abc", "9223372036854775808"})
    void anIdTheDatabaseCannotHoldReachesNothing(String id) throws Exception {
        assertThat(ani.get("/api/reminders/" + id).statusCode()).isEqualTo(404);
        assertThat(ani.put("/api/reminders/" + id, PAY_RENT).statusCode()).isEqualTo(404);
        assertThat(ani.delete("/api/reminders/" + id).statusCode()).isEqualTo(404);
        verifyNoInteractions(repository);
    }

    @Test
    void anInvalidChangeReachesNothing() throws Exception {
        var response = ani.put("/api/reminders/9", PAY_RENT.replace("09:00", "24:00"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("\"fields\":{\"time\":");
        verifyNoInteractions(repository);
    }

    @Test
    void aFailedChangeSaysNothingAboutTheCause() throws Exception {
        when(repository.update(anyLong(), anyLong(), any())).thenThrow(new IllegalStateException("secret cause"));

        var response = ani.put("/api/reminders/9", PAY_RENT);

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
    }

    @Test
    void aDeleteGetsTheUserOfTheSessionAndTheIdOfThePath() throws Exception {
        when(repository.delete(1, 9)).thenReturn(true);

        var response = ani.delete("/api/reminders/9?userId=2");

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.body()).isEmpty();
        verify(repository).delete(1, 9);
    }

    @Test
    void aDeleteThatHitsNoRowIsNotFound() throws Exception {
        var response = ani.delete("/api/reminders/9");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("{\"error\":\"not_found\",\"fields\":{}}");
    }

    @Test
    void aFailedDeleteSaysNothingAboutTheCause() throws Exception {
        when(repository.delete(anyLong(), anyLong())).thenThrow(new IllegalStateException("secret cause"));

        var response = ani.delete("/api/reminders/9");

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
    }
}
