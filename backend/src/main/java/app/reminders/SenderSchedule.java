package app.reminders;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Looks every second for what is due. Tests switch it off and call the sender themselves. */
@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty(name = "reminders.sender.enabled", matchIfMissing = true)
class SenderSchedule {
    private final Sender sender;

    SenderSchedule(Sender sender) {
        this.sender = sender;
    }

    @Scheduled(fixedDelayString = "PT1S")
    void sendDue() {
        sender.sendDue();
    }
}
