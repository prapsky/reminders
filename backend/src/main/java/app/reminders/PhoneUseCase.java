package app.reminders;

interface PhoneUseCase {
    /** The phone of this session. Throws {@link Refusal.SessionEnded}. */
    void save(String sessionId, PushSubscription phone);
}
