package app.reminders.adapter.persistence.notification;

import app.reminders.adapter.persistence.Query;
import app.reminders.adapter.persistence.table.PhoneTable;
import app.reminders.adapter.persistence.table.ReminderTable;
import app.reminders.adapter.persistence.table.SessionTable;
import app.reminders.domain.notification.Delivery;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

record FindNotificationQuery(Delivery delivery, Instant now) {
    Query build() {
        String sql = """
                SELECT r.%1$s, r.%2$s, p.%3$s, p.%4$s, p.%5$s
                FROM %6$s r
                JOIN %7$s p ON p.%8$s = :session
                JOIN %9$s s ON s.%10$s = p.%8$s AND s.%11$s > :nowMillis
                WHERE r.%12$s = :reminder AND r.%13$s = :dueAt"""
                .formatted(ReminderTable.TITLE, ReminderTable.DESCRIPTION, PhoneTable.ENDPOINT, PhoneTable.P256DH,
                        PhoneTable.AUTH, ReminderTable.TABLE, PhoneTable.TABLE, PhoneTable.SESSION,
                        SessionTable.TABLE, SessionTable.KEY, SessionTable.EXPIRY, ReminderTable.ID,
                        ReminderTable.DUE_AT);
        return new Query(sql, Map.of("reminder", delivery.reminderId(),
                "dueAt", delivery.dueAt().atOffset(ZoneOffset.UTC), "session", delivery.session(),
                "nowMillis", now.toEpochMilli()));
    }
}
