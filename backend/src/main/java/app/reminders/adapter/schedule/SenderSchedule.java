package app.reminders.adapter.schedule;

import app.reminders.application.notification.Sender;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty(name = "reminders.sender.enabled", matchIfMissing = true)
public class SenderSchedule {
    private final Sender sender;

    SenderSchedule(Sender sender) {
        this.sender = sender;
    }

    @Scheduled(fixedDelayString = "PT1S")
    void sendDue() {
        sender.sendDue();
    }
}
