package app.reminders.application.notification;

import app.reminders.domain.notification.Delivery;
import app.reminders.domain.notification.Notification;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DeliveryRepository {
    /** Writes the deliveries of up to {@code limit} reminders that have come due; returns how many it took. */
    int queueDue(Instant now, int limit);

    List<Delivery> claim(Instant now, Instant until, int limit, List<String> busyHosts);

    /** Empty = the delivery no longer holds at {@code now}, and nothing is to be sent. */
    Optional<Notification> find(Delivery delivery, Instant now);

    void delete(Delivery delivery);

    void retry(Delivery delivery, Instant at);
}
