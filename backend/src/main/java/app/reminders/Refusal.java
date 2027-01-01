package app.reminders;

import java.time.Duration;

abstract sealed class Refusal extends RuntimeException {
    private Refusal() {
        super(null, null, false, false);
    }

    /** Also for what belongs to someone else. */
    static final class NotFound extends Refusal {}

    static final class EmailTaken extends Refusal {}

    static final class WrongCredentials extends Refusal {}

    static final class SessionEnded extends Refusal {}

    static final class LinkNotValid extends Refusal {}

    static final class TooManyAttempts extends Refusal {
        final Duration wait;

        TooManyAttempts(Duration wait) {
            this.wait = wait;
        }
    }
}
