package app.reminders.domain.reminder;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.domain.reminder.DueMoment.Problem;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class DueMomentTest {
    private static final Instant NOW = Instant.parse("2027-01-11T09:00:00Z");
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    private static DueMoment.Result of(String date, String time, ZoneId zone, Instant now) {
        return DueMoment.of(LocalDate.parse(date), LocalTime.parse(time), zone, now);
    }

    @Test
    void aTimeSkippedByAClockChangeMovesLaterAndARepeatedOneMeansTheFirst() {
        assertThat(of("2027-03-28", "02:30", BERLIN, NOW).at()).isEqualTo(Instant.parse("2027-03-28T01:30:00Z"));
        assertThat(of("2027-10-31", "02:30", BERLIN, NOW).at()).isEqualTo(Instant.parse("2027-10-31T00:30:00Z"));
    }

    @Test
    void theMomentIsLaterThanNow() {
        var utc = ZoneId.of("Etc/UTC");

        assertThat(of("2027-01-11", "09:00", utc, NOW).problem()).isEqualTo(Problem.IN_PAST);
        assertThat(of("2027-01-11", "09:00", utc, NOW.minusNanos(1)).problem()).isNull();
    }

    @Test
    void theYearInUtcHasFourDigits() {
        assertThat(of("9999-12-31", "23:59", ZoneId.of("Etc/UTC"), NOW).problem()).isNull();
        assertThat(of("9999-12-31", "23:59", ZoneId.of("America/New_York"), NOW).problem())
                .isEqualTo(Problem.AFTER_YEAR_9999);
    }
}
