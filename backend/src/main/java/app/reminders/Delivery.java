package app.reminders;

import java.time.Instant;

/**
 * A claimed notification: what it is, how often it has been tried (this time counted) and what to send. The phone is
 * null when there is none any more.
 */
record Delivery(long reminderId, Instant dueAt, String session, String host, int attempts, String title,
        String description, PushSubscription phone) {
    @Override
    public String toString() {
        return "Delivery"; // title and description are private
    }
}
