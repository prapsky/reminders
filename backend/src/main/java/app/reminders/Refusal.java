package app.reminders;

import java.time.Duration;

/** What a service refuses to do. It knows no HTTP: {@link ApiErrorController} gives each one its code. */
abstract sealed class Refusal extends RuntimeException {
    private Refusal() {
        super(null, null, false, false);
    }

    /** Also for what belongs to someone else. */
    static final class NotFound extends Refusal {}

    static final class EmailTaken extends Refusal {}

    static final class WrongCredentials extends Refusal {}

    /** The signed-in user or their session is gone. */
    static final class SessionEnded extends Refusal {}

    /** A reset link that is unknown, used or older than 1 hour. */
    static final class LinkNotValid extends Refusal {}

    static final class TooManyAttempts extends Refusal {
        final Duration wait;

        TooManyAttempts(Duration wait) {
            this.wait = wait;
        }
    }
}
