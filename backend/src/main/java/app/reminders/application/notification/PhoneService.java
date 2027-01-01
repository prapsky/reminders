package app.reminders.application.notification;

import app.reminders.application.account.SessionRepository;
import app.reminders.domain.Refusal;
import app.reminders.domain.notification.PushSubscription;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PhoneService implements PhoneUseCase {
    private final PhoneRepository phones;

    private final SessionRepository sessions;

    PhoneService(PhoneRepository phones, SessionRepository sessions) {
        this.phones = phones;
        this.sessions = sessions;
    }

    /**
     * One writer at a time: two at the same moment would both find nothing to replace. This lock comes before the
     * session's, because a sign-out holds the session and then wants the phone.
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
