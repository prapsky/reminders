package app.reminders.application.reminder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.reminders.domain.Refusal;
import app.reminders.domain.reminder.Reminder;
import app.reminders.domain.reminder.ReminderInput;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ReminderServiceTest {
    private final ReminderRepository reminders = mock(ReminderRepository.class);
    private final ReminderService service = new ReminderService(reminders);
    private final Instant due = Instant.parse("2027-01-11T02:00:00Z");
    private final ReminderInput input = new ReminderInput("Pay rent", null, due);
    private final Reminder stored = new Reminder(9, "Pay rent", null, due);

    @Test
    void whatTheRepositoryStoresAndFindsIsReturned() {
        when(reminders.create(7, input, null)).thenReturn(Optional.of(stored));
        when(reminders.find(7, 9)).thenReturn(Optional.of(stored));
        when(reminders.update(7, 9, input)).thenReturn(Optional.of(stored));
        when(reminders.delete(7, 9)).thenReturn(true);

        assertThat(service.create(7, input, null)).isEqualTo(stored);
        assertThatThrownBy(() -> service.create(8, input, null)).isInstanceOf(Refusal.SessionEnded.class);
        assertThat(service.get(7, 9)).isEqualTo(stored);
        assertThat(service.change(7, 9, input)).isEqualTo(stored);
        service.delete(7, 9);
    }

    @Test
    void noRowOfThisUserIsNotFound() {
        assertThatThrownBy(() -> service.get(7, 9)).isInstanceOf(Refusal.NotFound.class);
        assertThatThrownBy(() -> service.change(7, 9, input)).isInstanceOf(Refusal.NotFound.class);
        assertThatThrownBy(() -> service.delete(7, 9)).isInstanceOf(Refusal.NotFound.class);
    }

    @Test
    void anErrorIsPassedOn() {
        var failure = new IllegalStateException("down");
        when(reminders.create(7, input, null)).thenThrow(failure);

        assertThatThrownBy(() -> service.create(7, input, null)).isSameAs(failure);
    }
}
