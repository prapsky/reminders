package app.reminders.application.reminder;

import app.reminders.domain.Refusal;
import app.reminders.domain.reminder.Reminder;
import app.reminders.domain.reminder.ReminderInput;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
class ReminderService implements ReminderUseCase {
    private final ReminderRepository reminders;

    ReminderService(ReminderRepository reminders) {
        this.reminders = reminders;
    }

    @Override
    public Reminder create(long userId, ReminderInput input, UUID requestId) {
        return reminders.create(userId, input, requestId).orElseThrow(Refusal.SessionEnded::new);
    }

    @Override
    public Reminder get(long userId, long id) {
        return reminders.find(userId, id).orElseThrow(Refusal.NotFound::new);
    }

    @Override
    public Reminder change(long userId, long id, ReminderInput input) {
        return reminders.update(userId, id, input).orElseThrow(Refusal.NotFound::new);
    }

    @Override
    public void delete(long userId, long id) {
        if (!reminders.delete(userId, id)) {
            throw new Refusal.NotFound();
        }
    }
}
