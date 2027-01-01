package app.reminders;

import static app.reminders.ReminderTable.*;

import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * No row comes back when the user is gone. The lock makes an insert wait for an account deletion under way instead of
 * failing on the foreign key. When this user's requestId is there already, that reminder is changed as
 * {@link UpdateReminderQuery} changes it; a null requestId conflicts with nothing.
 */
record InsertReminderQuery(long userId, ReminderInput input, UUID requestId) {
    Query build() {
        String sql = """
                INSERT INTO %1$s (%2$s, %3$s, %4$s, %5$s, %6$s)
                SELECT %7$s, :title, :description, :dueAt, :requestId FROM %8$s WHERE %7$s = :userId FOR KEY SHARE
                ON CONFLICT (%2$s, %6$s) WHERE %6$s IS NOT NULL DO UPDATE
                SET %3$s = EXCLUDED.%3$s, %4$s = EXCLUDED.%4$s, %5$s = EXCLUDED.%5$s
                RETURNING %9$s"""
                .formatted(TABLE, USER_ID, TITLE, DESCRIPTION, DUE_AT, REQUEST_ID, UserTable.ID, UserTable.TABLE,
                        COLUMNS);
        var params = values(userId, input);
        params.put("requestId", requestId);
        return new Query(sql, params);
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
