package app.reminders;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

/**
 * What a delivery sends and where, as of {@code now}. No row when it no longer holds: the reminder is deleted or has
 * another due time, or its session has ended or expired, or has no phone.
 */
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
