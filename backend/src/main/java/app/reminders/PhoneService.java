package app.reminders;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A session has one phone and an endpoint one session: the newest wins (PLAN.md decision 31). */
@Service
class PhoneService implements PhoneUseCase {
    private final PhoneRepository phones;

    private final SessionRepository sessions;

    PhoneService(PhoneRepository phones, SessionRepository sessions) {
        this.phones = phones;
        this.sessions = sessions;
    }

    /**
     * One writer at a time, because two at the same moment would both find nothing to replace. The lock comes before
     * the session's: a sign-out holds the session and then wants the phone.
     */
    @Override
    @Transactional
    public void save(String sessionId, PushSubscription phone) {
        phones.lockWrites();
        String key = sessions.hold(sessionId).orElseThrow(Refusal.SessionEnded::new);
        phones.delete(key, phone.endpoint());
        phones.insert(key, phone);
    }
}
