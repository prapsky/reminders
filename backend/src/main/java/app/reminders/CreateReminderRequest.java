package app.reminders;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.regex.Pattern;

/** The body of POST /api/reminders as sent: ReminderInput of CONTRACT.md and the optional requestId. */
record CreateReminderRequest(
        String title, String description, String date, String time, String timeZone, String requestId) {
    // UUID.fromString alone also takes shortened groups such as 1-2-3-4-5
    private static final Pattern UUID_FORM = Pattern.compile("\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}");

    /** requestId is null when not sent. */
    record Input(ReminderInput reminder, UUID requestId) {}

    /**
     * @param now the reminder must be due later than this
     * @throws ApiException naming every invalid field
     */
    Input toInput(Instant now) {
        var fields = new LinkedHashMap<String, String>();
        var reminder = new ReminderRequest(title, description, date, time, timeZone).read(now, fields);
        UUID id = null;
        if (requestId != null) {
            String text = Spaces.strip(requestId);
            if (UUID_FORM.matcher(text).matches()) {
                id = UUID.fromString(text);
            } else {
                fields.put("requestId", "not_valid");
            }
        }
        if (!fields.isEmpty()) {
            throw ApiException.invalid(fields);
        }
        return new Input(reminder, id);
    }
}
