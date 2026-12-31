package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The field rules of PRD section 4 and the conversion to a moment. */
class ReminderRequestTest {
    private static final Instant NOW = Instant.parse("2027-01-10T01:00:00Z"); // 08:00 in Jakarta
    private static final String KEY = "\uD83D\uDD11"; // one code point, two UTF-16 units
    /** No-break, figure, narrow no-break and ideographic space, among ordinary ones. */
    private static final String SPACES = " \t\n\u00A0\u2007\u202F\u3000 ";

    private static ReminderRequest request(String title, String description) {
        return new ReminderRequest(title, description, "2027-01-11", "09:00", "Asia/Jakarta");
    }

    private static Map<String, String> refusal(ReminderRequest request) {
        ApiException refusal = catchThrowableOfType(ApiException.class, () -> request.toInput(NOW));
        assertThat(refusal).as("refused: %s", request).isNotNull();
        return refusal.fields;
    }

    private static ReminderInput at(String date, String time, String zone) {
        return new ReminderRequest("t", null, date, time, zone).toInput(NOW);
    }

    @Test
    void textsAreStrippedOfAllOuterSpacesAndAnEmptyDescriptionIsNone() {
        var input = request(SPACES + "Pay\u00A0rent" + SPACES, SPACES).toInput(NOW);

        assertThat(input).isEqualTo(
                new ReminderInput("Pay\u00A0rent", null, Instant.parse("2027-01-11T02:00:00Z")));
        assertThat(request("t", null).toInput(NOW).description()).isNull();
        assertThat(request("t", "").toInput(NOW).description()).isNull();
    }

    @Test
    void theLongestTextsAreCountedInCodePointsAfterStripping() {
        var input = request(" " + KEY.repeat(100) + " ", " " + KEY.repeat(1000) + " ").toInput(NOW);

        assertThat(input.title()).isEqualTo(KEY.repeat(100));
        assertThat(input.description()).isEqualTo(KEY.repeat(1000));
        assertThat(refusal(request(KEY.repeat(101), KEY.repeat(1001))))
                .isEqualTo(Map.of("title", "too_long", "description", "too_long"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\u00A0", "\u3000\u3000", SPACES})
    void aTitleOfOnlySpacesIsMissing(String title) {
        assertThat(refusal(request(title, null))).isEqualTo(Map.of("title", "missing"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\u0000b", "\u0000", "a\uD800", "\uDC00b"})
    void textThatTheDatabaseCannotHoldIsNotValid(String text) {
        assertThat(refusal(request(text, text)))
                .isEqualTo(Map.of("title", "not_valid", "description", "not_valid"));
    }

    @Test
    void everyFieldThatIsNotSentIsNamed() {
        assertThat(refusal(new ReminderRequest(null, null, null, null, null))).isEqualTo(
                Map.of("title", "missing", "date", "missing", "time", "missing", "timeZone", "missing"));
        assertThat(refusal(new ReminderRequest("", "", "", " ", ""))).isEqualTo(
                Map.of("title", "missing", "date", "missing", "time", "missing", "timeZone", "missing"));
    }

    @ParameterizedTest
    @CsvSource({
        "date, 2027-02-30", "date, 2027-02-29", "date, 2027-13-01", "date, 2027-1-5", "date, 11/01/2027",
        "date, +2027-01-11", "date, +999999999-01-01", "date, 2027-01-11T00:00",
        "time, 9:00", "time, 24:00", "time, 09:60", "time, 09:00:30", "time, 0900",
        "timeZone, +07:00", "timeZone, Z", "timeZone, UTC+7", "timeZone, Asia/Nowhere", "timeZone, asia/jakarta"
    })
    void aDateTimeOrZoneThatIsNotWrittenAsAgreedIsNotValid(String field, String value) {
        var request = new ReminderRequest(
                "t",
                null,
                field.equals("date") ? value : "2027-01-11",
                field.equals("time") ? value : "09:00",
                field.equals("timeZone") ? value : "Asia/Jakarta");

        assertThat(refusal(request)).isEqualTo(Map.of(field, "not_valid"));
    }

    @Test
    void theMomentMustBeLaterThanNowToTheInstant() {
        assertThat(refusal(new ReminderRequest("t", null, "2027-01-10", "08:00", "Asia/Jakarta")))
                .isEqualTo(Map.of("date", "in_past"));
        assertThat(at("2027-01-10", "08:01", "Asia/Jakarta").dueAt()).isEqualTo("2027-01-10T01:01:00Z");
        // a nanosecond before the minute it is still to come, a nanosecond after it is not
        var request = new ReminderRequest("t", null, "2027-01-10", "08:01", "Asia/Jakarta");
        Instant due = Instant.parse("2027-01-10T01:01:00Z");
        assertThat(request.toInput(due.minusNanos(1)).dueAt()).isEqualTo(due);
        assertThat(catchThrowableOfType(ApiException.class, () -> request.toInput(due.plusNanos(1))).fields)
                .isEqualTo(Map.of("date", "in_past"));
    }

    @Test
    void thePastIsNotToldWhileAnotherPartOfTheMomentIsWrong() {
        assertThat(refusal(new ReminderRequest("t", null, "2020-01-01", "9:00", "Asia/Jakarta")))
                .isEqualTo(Map.of("time", "not_valid"));
    }

    @Test
    void theTimeIsReadInTheUsersZone() {
        assertThat(at("2027-01-12", "09:00", "Asia/Tokyo").dueAt()).isEqualTo("2027-01-12T00:00:00Z");
        assertThat(at("2027-01-12", "09:00", "UTC").dueAt()).isEqualTo("2027-01-12T09:00:00Z");
        assertThat(at("2028-02-29", "09:00", "Asia/Jakarta").dueAt()).isEqualTo("2028-02-29T02:00:00Z");
    }

    @Test
    void aSkippedTimeMovesLaterAndARepeatedTimeMeansTheFirst() {
        // PLAN.md decision 13. Berlin jumps from 02:00 to 03:00 on 28 March and falls back on 31 October 2027.
        assertThat(at("2027-03-28", "02:30", "Europe/Berlin").dueAt()).isEqualTo("2027-03-28T01:30:00Z"); // 03:30
        assertThat(at("2027-10-31", "02:30", "Europe/Berlin").dueAt()).isEqualTo("2027-10-31T00:30:00Z"); // +02:00
    }

    @Test
    void aMomentWhoseUtcYearHasFiveDigitsIsNotValid() {
        assertThat(at("9999-12-31", "23:59", "UTC").dueAt()).isEqualTo("9999-12-31T23:59:00Z");
        assertThat(refusal(new ReminderRequest("t", null, "9999-12-31", "23:59", "America/New_York")))
                .isEqualTo(Map.of("date", "not_valid"));
    }
}
