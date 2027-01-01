package app.reminders;

import static app.reminders.DeliveryTable.*;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

/** Try again at {@code at}. Only for the sender whose attempt is still the latest one. */
record RetryDeliveryQuery(Delivery delivery, Instant at) {
    Query build() {
        String sql = "UPDATE %s SET %s = :at WHERE %s = :reminder AND %s = :dueAt AND %s = :session AND %s = :attempts"
                .formatted(TABLE, NEXT_ATTEMPT_AT, REMINDER, DUE_AT, SESSION, ATTEMPTS);
        return new Query(sql, Map.of("at", at.atOffset(ZoneOffset.UTC), "reminder", delivery.reminderId(),
                "dueAt", delivery.dueAt().atOffset(ZoneOffset.UTC), "session", delivery.session(),
                "attempts", delivery.attempts()));
    }
}
