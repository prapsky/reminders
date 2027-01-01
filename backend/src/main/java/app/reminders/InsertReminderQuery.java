package app.reminders;

import static app.reminders.ReminderTable.*;

import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

/**
 * No row comes back when the user is gone. The lock makes an insert wait for an account deletion under way instead of
 * failing on the foreign key.
 */
record InsertReminderQuery(long userId, ReminderInput input) {
    Query build() {
        String sql = """
                INSERT INTO %s (%s, %s, %s, %s)
                SELECT %s, :title, :description, :dueAt FROM %s WHERE %s = :userId FOR KEY SHARE
                RETURNING %s"""
                .formatted(TABLE, USER_ID, TITLE, DESCRIPTION, DUE_AT, UserTable.ID, UserTable.TABLE, UserTable.ID,
                        COLUMNS);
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
