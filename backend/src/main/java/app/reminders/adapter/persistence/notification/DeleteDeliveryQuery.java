package app.reminders.adapter.persistence.notification;

import static app.reminders.adapter.persistence.table.DeliveryTable.*;

import app.reminders.adapter.persistence.Query;
import app.reminders.domain.notification.Delivery;
import java.time.ZoneOffset;
import java.util.Map;

record DeleteDeliveryQuery(Delivery delivery) {
    Query build() {
        String sql = "DELETE FROM %s WHERE %s = :reminder AND %s = :dueAt AND %s = :session"
                .formatted(TABLE, REMINDER, DUE_AT, SESSION);
        return new Query(sql, Map.of("reminder", delivery.reminderId(),
                "dueAt", delivery.dueAt().atOffset(ZoneOffset.UTC), "session", delivery.session()));
    }
}
