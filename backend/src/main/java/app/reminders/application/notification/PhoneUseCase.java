package app.reminders.application.notification;

import app.reminders.domain.Refusal;
import app.reminders.domain.notification.PushSubscription;

public interface PhoneUseCase {
    /** The phone of this session. Throws {@link Refusal.SessionEnded}. */
    void save(String sessionId, PushSubscription phone);
}
