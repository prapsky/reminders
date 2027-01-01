package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PhoneServiceTest {
    private final PhoneRepository phones = mock(PhoneRepository.class);
    private final PhoneService service =
            new PhoneService(phones, new PushSettings("public-key", "private-key", "mailto:reminders@example.com", List.of()));
    private final PushSubscription phone = new PushSubscription("https://a/1", "p", "a");

    @Test
    void theWriteLockComesBeforeTheSessionsAndTheOldPhoneGoesBeforeTheNewOneComes() {
        when(phones.holdSession("id-1")).thenReturn(Optional.of("key-1"));

        service.save("id-1", phone);

        var order = inOrder(phones);
        order.verify(phones).lockWrites();
        order.verify(phones).holdSession("id-1");
        order.verify(phones).delete("key-1", "https://a/1");
        order.verify(phones).insert("key-1", phone);
    }

    @Test
    void aSessionThatHasEndedIsRefusedAndNothingIsWritten() {
        assertThatThrownBy(() -> service.save("ended", phone)).isInstanceOf(Refusal.SessionEnded.class);

        verify(phones, never()).delete(any(), any());
        verify(phones, never()).insert(any(), any());
    }

    @Test
    void thePushKeyIsThePublicOne() {
        assertThat(service.publicKey()).isEqualTo("public-key");
    }
}
