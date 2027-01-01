package app.reminders.application.account;

import java.time.Instant;

public interface SignInFailureRepository {
    /** Counts one more attempt, unless the count is at the limit already (false). */
    boolean count(String address, String email, int limit, Instant now, Instant until);

    Instant expiresAt(String address, String email);

    void forget(String address, String email);

    void uncount(String address, String email);

    void forgetUser(long userId);

    void deleteExpired(Instant now);
}
