package app.reminders;

import java.util.List;

/** What the controller sees of the list. */
interface ListRemindersUseCase {
    /** null = not sent. */
    record Input(long userId, Integer limit, Integer offset) {}

    /** limit and offset are the values really used. */
    record Output(List<Reminder> items, long total, int limit, int offset) {}

    Output list(Input input);
}
