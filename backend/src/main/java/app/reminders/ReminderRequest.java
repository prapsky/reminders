package app.reminders;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/** ReminderInput of CONTRACT.md as sent: the one place with its field rules, for every endpoint that takes it. */
record ReminderRequest(String title, String description, String date, String time, String timeZone) {
    private static final int MAX_TITLE = 100;
    private static final int MAX_DESCRIPTION = 1000;
    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern TIME = Pattern.compile("\\d{2}:\\d{2}");

    /**
     * @param now the reminder must be due later than this
     * @throws ApiException naming every invalid field
     */
    ReminderInput toInput(Instant now) {
        var fields = new LinkedHashMap<String, String>();
        var input = read(now, fields);
        if (!fields.isEmpty()) {
            throw ApiException.invalid(fields);
        }
        return input;
    }

    /** Puts every invalid field in {@code fields}; the result counts only when none was put. */
    ReminderInput read(Instant now, Map<String, String> fields) {
        String cleanTitle = Spaces.strip(title);
        if (cleanTitle.isEmpty()) {
            fields.put("title", "missing");
        } else {
            checkText(fields, "title", cleanTitle, MAX_TITLE);
        }
        String cleanDescription = Spaces.strip(description);
        checkText(fields, "description", cleanDescription, MAX_DESCRIPTION);

        LocalDate day = read(fields, "date", date, text -> DATE.matcher(text).matches() ? LocalDate.parse(text) : null);
        LocalTime minute = read(fields, "time", time, text -> TIME.matcher(text).matches() ? LocalTime.parse(text) : null);
        // region names only: ZoneId.of would also take offsets such as +07:00
        ZoneId zone = read(fields, "timeZone", timeZone,
                text -> ZoneId.getAvailableZoneIds().contains(text) ? ZoneId.of(text) : null);

        Instant dueAt = null;
        if (day != null && minute != null && zone != null) {
            // a time skipped by a clock change moves later, a repeated one means the first (PLAN.md decision 13)
            dueAt = day.atTime(minute).atZone(zone).toInstant();
            if (!dueAt.isAfter(now)) {
                fields.put("date", "in_past");
            } else if (dueAt.atOffset(ZoneOffset.UTC).getYear() > 9999) {
                fields.put("date", "not_valid"); // the contract writes a year with four digits
            }
        }
        return new ReminderInput(cleanTitle, cleanDescription.isEmpty() ? null : cleanDescription, dueAt);
    }

    /** Names what PostgreSQL cannot hold (U+0000, half a surrogate pair) and what is too long. */
    private static void checkText(Map<String, String> fields, String field, String text, int max) {
        if (text.codePoints().anyMatch(c -> c == 0 || Character.getType(c) == Character.SURROGATE)) {
            fields.put(field, "not_valid");
        } else if (text.codePointCount(0, text.length()) > max) {
            fields.put(field, "too_long");
        }
    }

    /** null, with the field named, when the value is not sent or the parser does not accept it. */
    private static <T> T read(Map<String, String> fields, String field, String raw, Function<String, T> parser) {
        String text = Spaces.strip(raw);
        if (text.isEmpty()) {
            fields.put(field, "missing");
            return null;
        }
        T value = null;
        try {
            value = parser.apply(text);
        } catch (DateTimeException e) {
            // such as 30 February or 24:00
        }
        if (value == null) {
            fields.put(field, "not_valid");
        }
        return value;
    }
}
