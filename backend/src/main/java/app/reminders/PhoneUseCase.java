package app.reminders;

/** What the controller sees of phones. */
interface PhoneUseCase {
    /** The phone of this session. Throws {@link Refusal.SessionEnded}. */
    void save(String sessionId, PushSubscription phone);
}
