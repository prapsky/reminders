package app.reminders.application.reminder;

import app.reminders.domain.Refusal;
import app.reminders.domain.reminder.Reminder;
import app.reminders.domain.reminder.ReminderInput;
import java.util.UUID;

public interface ReminderUseCase {
    /**
     * A requestId that already made one of this user's reminders changes that one instead. requestId may be null.
     * Throws {@link Refusal.SessionEnded} when the user is gone.
     */
    Reminder create(long userId, ReminderInput input, UUID requestId);

    /** Throws {@link Refusal.NotFound}. */
    Reminder get(long userId, long id);

    /** Throws {@link Refusal.NotFound}. */
    Reminder change(long userId, long id, ReminderInput input);

    /** Throws {@link Refusal.NotFound}. */
    void delete(long userId, long id);
}
