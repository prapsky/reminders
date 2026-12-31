package app.reminders;

import java.util.List;

/** What the list service needs from the database. */
interface ReminderPageRepository {
    record Page(List<Reminder> items, long total) {}

    /** One page and the total for the same user, as they were at one moment. */
    Page findPage(ListParam param);
}
