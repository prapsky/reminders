package app.reminders.adapter.web.reminder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.reminders.application.reminder.ListRemindersUseCase;
import app.reminders.application.reminder.ReminderUseCase;
import app.reminders.domain.Refusal;
import app.reminders.domain.reminder.Reminder;
import app.reminders.domain.reminder.ReminderInput;
import app.reminders.support.SignedInClient;
import app.reminders.support.TestPostgres;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReminderControllerTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    @MockitoBean
    ListRemindersUseCase lists;

    @MockitoBean
    ReminderUseCase reminders;

    @TestBean
    PasswordEncoder passwords;

    static PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(4);
    }

    private SignedInClient ani;

    @BeforeEach
    void signUp() throws Exception {
        TestPostgres.emptyTables(db);
        ani = SignedInClient.signUp(port, "ani@example.com");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
        "-,               -,   -",
        "?limit=&offset=, -,   -",
        "?limit=1,        1,   -",
        "?limit=100&offset=999999999, 100, 999999999"
    })
    void theUseCaseGetsTheUserOfTheSessionAndTheTypedPage(String query, Integer limit, Integer offset)
            throws Exception {
        var input = new ListRemindersUseCase.Input(1, limit, offset);
        when(lists.list(input)).thenReturn(new ListRemindersUseCase.Output(List.of(), 0, 100, 0));

        var response = ani.get("/api/reminders" + (query == null ? "" : query));

        assertThat(response.statusCode()).isEqualTo(200);
        verify(lists).list(input);
    }

    @Test
    void theReplyShowsWhatTheServiceUsedNotWhatWasAsked() throws Exception {
        when(lists.list(any())).thenReturn(new ListRemindersUseCase.Output(
                List.of(new Reminder(9, "Pay rent", null, Instant.parse("2027-01-11T02:00:00Z"))), 8, 5, 3));

        assertThat(ani.get("/api/reminders?limit=50&userId=2").body()).isEqualTo(
                "{\"data\":[{\"id\":9,\"title\":\"Pay rent\",\"description\":null,\"dueAt\":\"2027-01-11T02:00:00Z\"}],"
                        + "\"meta\":{\"total\":8,\"limit\":5,\"offset\":3}}");
        verify(lists).list(new ListRemindersUseCase.Input(1, 50, null));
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
        verifyNoInteractions(lists);
    }

    @Test
    void anUnexpectedErrorSaysNothingAboutTheCause() throws Exception {
        when(lists.list(any())).thenThrow(new IllegalStateException("secret cause"));

        var response = ani.get("/api/reminders");

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
    }

    private static final String PAY_RENT = """
            {"title":" Pay rent ","description":"","date":"2027-01-11","time":"09:00","timeZone":"Asia/Jakarta"}""";

    @Test
    void theUseCaseGetsTheUserOfTheSessionAndTheTypedInput() throws Exception {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        var input = new ReminderInput("Pay rent", null, due);
        when(reminders.create(1, input, null)).thenReturn(new Reminder(9, "Stored", "as is", due));

        var response = ani.post("/api/reminders", PAY_RENT);

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).isEqualTo(
                "{\"id\":9,\"title\":\"Stored\",\"description\":\"as is\",\"dueAt\":\"2027-01-11T02:00:00Z\"}");
        verify(reminders).create(1, input, null);
    }

    private static final String REQUEST_ID = "0f8b6c1e-2d4a-4b7f-9a3e-5c1d2e3f4a5b";

    private static String withRequestId(String body, String json) {
        return body.replace("{", "{\"requestId\":" + json + ",");
    }

    @Test
    void aCreateGetsTheRequestIdAndNeverRepliesIt() throws Exception {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        var input = new ReminderInput("Pay rent", null, due);
        var requestId = UUID.fromString(REQUEST_ID);
        when(reminders.create(1, input, requestId)).thenReturn(new Reminder(9, "Pay rent", null, due));

        var response = ani.post("/api/reminders",
                withRequestId(PAY_RENT, "\"" + REQUEST_ID.toUpperCase() + "\""));

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).doesNotContain("requestId", REQUEST_ID);
        verify(reminders).create(1, input, requestId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"\"", "\"abc\"", "\"1-2-3-4-5\"", "\"0f8b6c1e2d4a4b7f9a3e5c1d2e3f4a5b\""})
    void aMalformedRequestIdIsNamedWithTheOtherFieldsAndReachesNothing(String json) throws Exception {
        var response = ani.post("/api/reminders", withRequestId(PAY_RENT.replace("09:00", "24:00"), json));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo(
                "{\"error\":\"invalid_input\",\"fields\":{\"time\":\"not_valid\",\"requestId\":\"not_valid\"}}");
        verifyNoInteractions(reminders);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"abc\"", "{}", "\"" + REQUEST_ID + "\""})
    void aChangeDoesNotReadARequestId(String json) throws Exception {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        var input = new ReminderInput("Pay rent", null, due);
        when(reminders.change(1, 9, input)).thenReturn(new Reminder(9, "Pay rent", null, due));

        assertThat(ani.put("/api/reminders/9", withRequestId(PAY_RENT, json)).statusCode()).isEqualTo(200);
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
        verifyNoInteractions(reminders);
    }

    @Test
    void aFailedSaveSaysNothingAboutTheCause() throws Exception {
        when(reminders.create(anyLong(), any(), any())).thenThrow(new IllegalStateException("secret cause"));

        var response = ani.post("/api/reminders", PAY_RENT);

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
    }

    @Test
    void oneReminderIsAskedForWithTheUserOfTheSession() throws Exception {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        when(reminders.get(1, 9)).thenReturn(new Reminder(9, "Pay rent", null, due));

        var response = ani.get("/api/reminders/9?userId=2");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(
                "{\"id\":9,\"title\":\"Pay rent\",\"description\":null,\"dueAt\":\"2027-01-11T02:00:00Z\"}");
    }

    @Test
    void aChangeGetsTheUserOfTheSessionTheIdOfThePathAndTheTypedInput() throws Exception {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        var input = new ReminderInput("Pay rent", null, due);
        when(reminders.change(1, 9, input)).thenReturn(new Reminder(9, "Stored", "as is", due));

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
        verifyNoInteractions(reminders);
    }

    @Test
    void anInvalidChangeReachesNothing() throws Exception {
        var response = ani.put("/api/reminders/9", PAY_RENT.replace("09:00", "24:00"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("\"fields\":{\"time\":");
        verifyNoInteractions(reminders);
    }

    @Test
    void aFailedChangeSaysNothingAboutTheCause() throws Exception {
        when(reminders.change(anyLong(), anyLong(), any())).thenThrow(new IllegalStateException("secret cause"));

        var response = ani.put("/api/reminders/9", PAY_RENT);

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
    }

    @Test
    void aDeleteGetsTheUserOfTheSessionAndTheIdOfThePath() throws Exception {
        var response = ani.delete("/api/reminders/9?userId=2");

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.body()).isEmpty();
        verify(reminders).delete(1, 9);
    }

    @Test
    void aDeleteThatHitsNoRowIsNotFound() throws Exception {
        doThrow(new Refusal.NotFound()).when(reminders).delete(1, 9);

        var response = ani.delete("/api/reminders/9");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("{\"error\":\"not_found\",\"fields\":{}}");
    }

    @Test
    void aFailedDeleteSaysNothingAboutTheCause() throws Exception {
        doThrow(new IllegalStateException("secret cause")).when(reminders).delete(anyLong(), anyLong());

        var response = ani.delete("/api/reminders/9");

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
    }
}
