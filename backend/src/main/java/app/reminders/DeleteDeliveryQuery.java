package app.reminders;

import static app.reminders.DeliveryTable.*;

import java.time.ZoneOffset;
import java.util.Map;

/** Nothing more is to be sent for this one. */
record DeleteDeliveryQuery(Delivery delivery) {
    Query build() {
        String sql = "DELETE FROM %s WHERE %s = :reminder AND %s = :dueAt AND %s = :session"
                .formatted(TABLE, REMINDER, DUE_AT, SESSION);
        return new Query(sql, Map.of("reminder", delivery.reminderId(),
                "dueAt", delivery.dueAt().atOffset(ZoneOffset.UTC), "session", delivery.session()));
    }
}
