package app.reminders.application.reminder;

import app.reminders.domain.reminder.Reminder;
import java.util.List;

public interface ReminderPageRepository {
    record Page(List<Reminder> items, long total) {}

    /** One page and the total for the same user, as they were at one moment. */
    Page findPage(ListParam param);
}
