package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReminderListServiceTest {
    private final ReminderRepository reminders = mock(ReminderRepository.class);
    private final ReminderListService service = new ReminderListService(reminders);

    @Test
    void thePageAndTheTotalAreThoseOfTheUser() {
        var paging = new Paging(2, 4);
        var items = List.of(new Reminder(9, "Pay rent", null, Instant.parse("2027-01-11T02:00:00Z")));
        when(reminders.count(7)).thenReturn(5L);
        when(reminders.list(7, paging)).thenReturn(items);

        assertThat(service.list(7, paging)).isEqualTo(new ReminderListService.ReminderPage(items, 5, paging));
    }

    @Test
    void noPageIsReadWhenThereIsNothing() {
        assertThat(service.list(7, new Paging(100, 0)).items()).isEmpty();
        verify(reminders, never()).list(anyLong(), any());
    }

    @Test
    void anErrorIsPassedOn() {
        var failure = new IllegalStateException("down");
        when(reminders.count(7)).thenThrow(failure);

        assertThatThrownBy(() -> service.list(7, new Paging(100, 0))).isSameAs(failure);
    }
}
