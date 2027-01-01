package app.reminders.adapter.web.reminder;

import app.reminders.adapter.web.error.ApiException;
import app.reminders.domain.Spaces;
import app.reminders.domain.reminder.ReminderInput;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.regex.Pattern;

record CreateReminderRequest(
        String title, String description, String date, String time, String timeZone, String requestId) {
    // UUID.fromString alone also takes shortened groups such as 1-2-3-4-5
    private static final Pattern UUID_FORM = Pattern.compile("\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}");

    record Input(ReminderInput reminder, UUID requestId) {}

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
