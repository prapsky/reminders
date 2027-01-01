package app.reminders.application.account;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetRepository {
    /** False = the user has had {@code limit} links that have not expired yet, and gets no other. */
    boolean create(byte[] tokenHash, long userId, Instant now, Instant expiresAt, int limit);

    /** Empty = no link with this hash works. */
    Optional<Long> findUser(byte[] tokenHash, Instant now);

    /** False = the link does not work: unknown, used or expired. */
    boolean use(byte[] tokenHash, Instant now);

    void useAll(long userId);

    void deleteExpired(Instant now);
}
