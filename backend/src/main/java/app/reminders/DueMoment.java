package app.reminders;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** When a reminder is due, for a day and a time in a zone. */
final class DueMoment {
    enum Problem { IN_PAST, AFTER_YEAR_9999 }

    /** {@code problem} is null when a reminder may be due at {@code at}. */
    record Result(Instant at, Problem problem) {}

    private DueMoment() {}

    static Result of(LocalDate day, LocalTime time, ZoneId zone, Instant now) {
        // a time skipped by a clock change moves later, a repeated one means the first (PLAN.md decision 13)
        Instant at = day.atTime(time).atZone(zone).toInstant();
        if (!at.isAfter(now)) {
            return new Result(at, Problem.IN_PAST);
        }
        // the contract writes a year with four digits
        return new Result(at, at.atOffset(ZoneOffset.UTC).getYear() > 9999 ? Problem.AFTER_YEAR_9999 : null);
    }
}
