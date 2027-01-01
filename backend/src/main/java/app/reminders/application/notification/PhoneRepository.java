package app.reminders.application.notification;

import app.reminders.domain.notification.PushSubscription;

public interface PhoneRepository {
    /** Waits until no other transaction is writing a phone. */
    void lockWrites();

    void delete(String session, String endpoint);

    /** Removes the session's phone if it still has this endpoint (false: it has another by now). */
    boolean deleteGone(String session, String endpoint);

    void insert(String session, PushSubscription phone);
}
