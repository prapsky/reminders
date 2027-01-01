package app.reminders.domain.notification;

import java.time.Duration;
import java.util.List;

/** What happens to a delivery after the push service's answer. {@code retryIn} is null unless it is tried again. */
public record AfterPush(Step step, Duration retryIn) {
    public enum Step { DONE, REMOVE_PHONE, RETRY, GIVE_UP, DROP }

    public static final List<Duration> WAITS = List.of(Duration.ofSeconds(10), Duration.ofSeconds(30), Duration.ofMinutes(1),
            Duration.ofMinutes(5), Duration.ofMinutes(15), Duration.ofHours(1), Duration.ofHours(3),
            Duration.ofHours(6), Duration.ofHours(12), Duration.ofHours(24));
    private static final Duration LONGEST_WAIT = Duration.ofHours(24);

    public static AfterPush of(PushOutcome outcome, Duration retryAfter, int attempts) {
        return switch (outcome) {
            case SENT -> new AfterPush(Step.DONE, null);
            case GONE -> new AfterPush(Step.REMOVE_PHONE, null);
            case REFUSED -> new AfterPush(Step.DROP, null);
            case LATER -> attempts > WAITS.size()
                    ? new AfterPush(Step.GIVE_UP, null)
                    : new AfterPush(Step.RETRY, longer(WAITS.get(attempts - 1), retryAfter));
        };
    }

    private static Duration longer(Duration wait, Duration asked) {
        if (asked.compareTo(wait) <= 0) {
            return wait;
        }
        return asked.compareTo(LONGEST_WAIT) > 0 ? LONGEST_WAIT : asked;
    }
}
