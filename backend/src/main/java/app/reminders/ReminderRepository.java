package app.reminders;

import java.util.Optional;
import java.util.UUID;

interface ReminderRepository {
    /** Empty = there is no such user (any more). */
    Optional<Reminder> create(long userId, ReminderInput input, UUID requestId);

    /** Locks until the transaction ends. */
    void lockAll(long userId);

    Optional<Reminder> find(long userId, long id);

    /** Empty = this user has no such reminder. */
    Optional<Reminder> update(long userId, long id, ReminderInput input);

    /** false = this user has no such reminder. */
    boolean delete(long userId, long id);
}
