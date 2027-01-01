package app.reminders.adapter.persistence.reminder;

import app.reminders.application.reminder.ListParam;
import app.reminders.application.reminder.ReminderPageRepository;
import app.reminders.domain.reminder.Reminder;
import java.util.List;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Repository
class ReminderPages implements ReminderPageRepository {
    private final JdbcReminderRepository reminders;

    ReminderPages(JdbcReminderRepository reminders) {
        this.reminders = reminders;
    }

    /** REPEATABLE_READ: the total and the page are read from the same snapshot. */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page findPage(ListParam param) {
        long total = reminders.count(param.userId());
        List<Reminder> items = total <= param.paging().offset()
                ? List.of()
                : reminders.list(param.userId(), param.paging());
        return new Page(items, total);
    }
}
