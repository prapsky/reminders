package app.reminders;

/** What the controller sees of phones and of the key they subscribe with. */
interface PhoneUseCase {
    /** What the browser takes as applicationServerKey when it subscribes. */
    String publicKey();

    /** The phone of this session. Throws {@link Refusal.SessionEnded}. */
    void save(String sessionId, PushSubscription phone);
}
