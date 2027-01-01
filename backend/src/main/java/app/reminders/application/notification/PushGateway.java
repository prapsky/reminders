package app.reminders.application.notification;

import app.reminders.domain.notification.PushOutcome;
import app.reminders.domain.notification.PushSubscription;
import java.time.Duration;

public interface PushGateway {
    /** {@code kind} says what happened without naming the phone; {@code retryAfter} is zero when not asked for. */
    record Reply(PushOutcome outcome, String kind, Duration retryAfter) {
        public Reply(PushOutcome outcome, String kind) {
            this(outcome, kind, Duration.ZERO);
        }
    }

    /** @param tag the same for every sending of one reminder's notification */
    Reply send(PushSubscription phone, String title, String description, String tag) throws InterruptedException;
}
