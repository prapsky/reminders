package app.reminders.application.reminder;

import org.springframework.stereotype.Service;

@Service
class ReminderListService implements ListRemindersUseCase {
    private final ReminderPageRepository pages;

    ReminderListService(ReminderPageRepository pages) {
        this.pages = pages;
    }

    @Override
    public Output list(Input input) {
        Paging paging = Paging.of(input.limit(), input.offset());
        var page = pages.findPage(new ListParam(input.userId(), paging));
        return new Output(page.items(), page.total(), paging.limit(), paging.offset());
    }
}
