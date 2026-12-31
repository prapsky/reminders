package app.reminders;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class ReminderListService {
    /** paging = the values really used. */
    record ReminderPage(List<Reminder> items, long total, Paging paging) {}

    private final ReminderRepository reminders;

    ReminderListService(ReminderRepository reminders) {
        this.reminders = reminders;
    }

    /** REPEATABLE_READ: the total and the page are read from the same snapshot. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReminderPage list(long userId, Paging paging) {
        long total = reminders.count(userId);
        List<Reminder> items = total == 0 ? List.of() : reminders.list(userId, paging);
        return new ReminderPage(items, total, paging);
    }
}
