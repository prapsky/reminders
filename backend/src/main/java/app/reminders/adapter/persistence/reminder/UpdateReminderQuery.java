package app.reminders.adapter.persistence.reminder;

import static app.reminders.adapter.persistence.table.ReminderTable.*;

import app.reminders.adapter.persistence.Query;
import app.reminders.domain.reminder.ReminderInput;

record UpdateReminderQuery(long userId, long id, ReminderInput input) {
    Query build() {
        String sql = "UPDATE %s SET %s = :title, %s = :description, %s = :dueAt WHERE %s = :userId AND %s = :id RETURNING %s"
                .formatted(TABLE, TITLE, DESCRIPTION, DUE_AT, USER_ID, ID, COLUMNS);
        var params = InsertReminderQuery.values(userId, input);
        params.put("id", id);
        return new Query(sql, params);
    }
}
