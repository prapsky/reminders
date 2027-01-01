package app.reminders.application.reminder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.reminders.domain.reminder.Reminder;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReminderListServiceTest {
    private final ReminderPageRepository pages = mock(ReminderPageRepository.class);
    private final ReminderListService service = new ReminderListService(pages);
    private final List<Reminder> items =
            List.of(new Reminder(9, "Pay rent", null, Instant.parse("2027-01-11T02:00:00Z")));

    @Test
    void onePageIsAskedForAndTheReplyShowsTheValuesUsed() {
        when(pages.findPage(new ListParam(7, new Paging(2, 4))))
                .thenReturn(new ReminderPageRepository.Page(items, 5));

        assertThat(service.list(new ListRemindersUseCase.Input(7, 2, 4)))
                .isEqualTo(new ListRemindersUseCase.Output(items, 5, 2, 4));
    }

    @Test
    void whatIsNotSentGetsTheDefault() {
        when(pages.findPage(new ListParam(7, new Paging(100, 0))))
                .thenReturn(new ReminderPageRepository.Page(List.of(), 0));

        assertThat(service.list(new ListRemindersUseCase.Input(7, null, null)))
                .isEqualTo(new ListRemindersUseCase.Output(List.of(), 0, 100, 0));
    }

    @Test
    void anErrorIsPassedOn() {
        var failure = new IllegalStateException("down");
        when(pages.findPage(new ListParam(7, new Paging(100, 0)))).thenThrow(failure);

        assertThatThrownBy(() -> service.list(new ListRemindersUseCase.Input(7, null, null))).isSameAs(failure);
    }
}
