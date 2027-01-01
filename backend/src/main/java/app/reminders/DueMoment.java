package app.reminders;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

final class DueMoment {
    enum Problem { IN_PAST, AFTER_YEAR_9999 }

    record Result(Instant at, Problem problem) {}

    private DueMoment() {}

    static Result of(LocalDate day, LocalTime time, ZoneId zone, Instant now) {
        // a time skipped by a clock change moves later, a repeated one means the first (PLAN.md decision 13)
        Instant at = day.atTime(time).atZone(zone).toInstant();
        if (!at.isAfter(now)) {
            return new Result(at, Problem.IN_PAST);
        }
        return new Result(at, at.atOffset(ZoneOffset.UTC).getYear() > 9999 ? Problem.AFTER_YEAR_9999 : null);
    }
}
