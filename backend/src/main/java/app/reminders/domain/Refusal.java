package app.reminders.domain;

import java.time.Duration;

public abstract sealed class Refusal extends RuntimeException {
    private Refusal() {
        super(null, null, false, false);
    }

    /** Also for what belongs to someone else. */
    public static final class NotFound extends Refusal {}

    public static final class EmailTaken extends Refusal {}

    public static final class WrongCredentials extends Refusal {}

    public static final class SessionEnded extends Refusal {}

    public static final class LinkNotValid extends Refusal {}

    public static final class TooManyAttempts extends Refusal {
        public final Duration wait;

        public TooManyAttempts(Duration wait) {
            this.wait = wait;
        }
    }
}
