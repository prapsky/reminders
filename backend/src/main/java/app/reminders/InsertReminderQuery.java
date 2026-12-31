package app.reminders;

import static app.reminders.ReminderTable.*;

import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

record InsertReminderQuery(long userId, ReminderInput input) {
    Query build() {
        String sql = "INSERT INTO %s (%s, %s, %s, %s) VALUES (:userId, :title, :description, :dueAt) RETURNING %s"
                .formatted(TABLE, USER_ID, TITLE, DESCRIPTION, DUE_AT, COLUMNS);
        return new Query(sql, values(userId, input));
    }

    /** The values of every field, also for an update. */
    static Map<String, Object> values(long userId, ReminderInput input) {
        var params = new HashMap<String, Object>(); // the description may be null
        params.put("userId", userId);
        params.put("title", input.title());
        params.put("description", input.description());
        params.put("dueAt", input.dueAt().atOffset(ZoneOffset.UTC));
        return params;
    }
}
