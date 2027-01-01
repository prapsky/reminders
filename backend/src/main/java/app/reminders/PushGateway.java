package app.reminders;

import java.time.Duration;

/** What the sender needs of a push service. */
interface PushGateway {
    /** {@code kind} says what happened without naming the phone; {@code retryAfter} is zero when not asked for. */
    record Reply(PushOutcome outcome, String kind, Duration retryAfter) {
        Reply(PushOutcome outcome, String kind) {
            this(outcome, kind, Duration.ZERO);
        }
    }

    /** @param tag the same for every sending of one reminder's notification */
    Reply send(PushSubscription phone, String title, String description, String tag) throws InterruptedException;
}
