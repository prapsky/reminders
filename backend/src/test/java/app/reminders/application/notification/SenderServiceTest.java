package app.reminders.application.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.reminders.domain.notification.Delivery;
import app.reminders.domain.notification.Notification;
import app.reminders.domain.notification.PushOutcome;
import app.reminders.domain.notification.PushSubscription;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SenderServiceTest {
    private static final Instant NOW = Instant.parse("2027-01-11T09:00:00Z");

    private final DeliveryRepository deliveries = mock(DeliveryRepository.class);
    private final PhoneRepository phones = mock(PhoneRepository.class);
    private final Delivery delivery = new Delivery(1, NOW, "session", "push.example.com", 1);
    private final PushSubscription phone = new PushSubscription("https://push.example.com/1", "p", "a");

    private void sendWith(PushGateway.Reply reply) {
        when(deliveries.claim(any(), any(), anyInt(), any())).thenReturn(List.of(delivery)).thenReturn(List.of());
        when(deliveries.find(delivery, NOW)).thenReturn(Optional.of(new Notification("title", null, phone)));
        PushGateway push = (to, title, description, tag) -> reply;
        var sender = new Sender(deliveries, phones, push, Clock.fixed(NOW, ZoneOffset.UTC), 1, 1, 1);
        sender.sendDue();
        sender.close();
    }

    @Test
    void aPhoneThatIsGoneIsRemovedWithItsDelivery() {
        when(phones.deleteGone("session", phone.endpoint())).thenReturn(true);

        sendWith(new PushGateway.Reply(PushOutcome.GONE, "status 410"));

        var order = inOrder(phones, deliveries);
        order.verify(phones).deleteGone("session", phone.endpoint());
        order.verify(deliveries).delete(delivery);
    }

    @Test
    void whatMayWorkLaterIsGivenALaterTime() {
        sendWith(new PushGateway.Reply(PushOutcome.LATER, "status 503"));

        verify(deliveries).retry(delivery, NOW.plus(Duration.ofSeconds(10)));
    }
}
