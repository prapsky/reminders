package app.reminders;

/** What the controller sees. Every method works on the reminders of one user only. */
interface ReminderUseCase {
    /** Throws {@link Refusal.SessionEnded} when the user is gone. */
    Reminder create(long userId, ReminderInput input);

    /** Throws {@link Refusal.NotFound}. */
    Reminder get(long userId, long id);

    /** Throws {@link Refusal.NotFound}. */
    Reminder change(long userId, long id, ReminderInput input);

    /** Throws {@link Refusal.NotFound}. */
    void delete(long userId, long id);
}
