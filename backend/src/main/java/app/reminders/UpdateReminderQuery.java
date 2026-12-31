package app.reminders;

import static app.reminders.ReminderTable.*;

/** Every field is replaced. No row comes back when the reminder is not this user's. */
record UpdateReminderQuery(long userId, long id, ReminderInput input) {
    Query build() {
        String sql = "UPDATE %s SET %s = :title, %s = :description, %s = :dueAt WHERE %s = :userId AND %s = :id RETURNING %s"
                .formatted(TABLE, TITLE, DESCRIPTION, DUE_AT, USER_ID, ID, COLUMNS);
        var params = InsertReminderQuery.values(userId, input);
        params.put("id", id);
        return new Query(sql, params);
    }
}
