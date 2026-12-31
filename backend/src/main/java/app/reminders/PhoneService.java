package app.reminders;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A session has one phone and an endpoint one session: the newest wins (PLAN.md decision 31). */
@Service
class PhoneService {
    private final PhoneRepository phones;

    PhoneService(PhoneRepository phones) {
        this.phones = phones;
    }

    /**
     * One writer at a time, because two at the same moment would both find nothing to replace. The lock comes before
     * the session's: a sign-out holds the session and then wants the phone.
     *
     * @return false when the session has ended
     */
    @Transactional
    public boolean save(String sessionId, PushSubscription phone) {
        phones.lockWrites();
        var session = phones.holdSession(sessionId);
        session.ifPresent(key -> {
            phones.delete(key, phone.endpoint());
            phones.insert(key, phone);
        });
        return session.isPresent();
    }
}
