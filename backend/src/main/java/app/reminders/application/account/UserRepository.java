package app.reminders.application.account;

import java.util.Optional;

public interface UserRepository {
    record User(long id, String email, String passwordHash, int passwordVersion) {}

    Optional<User> findByEmail(String email);

    Optional<String> findEmail(long id);

    /** Empty = there is no such user. */
    Optional<Integer> findPasswordVersion(long id);

    /** Until the transaction ends, nothing can be added for this user. False = there is no such user. */
    boolean lock(long id);

    void setPassword(long id, String passwordHash);

    void delete(long id);

    /** The new user's id; empty = the email already has an account. */
    Optional<Long> create(String email, String passwordHash);
}
