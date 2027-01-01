package app.reminders.domain.notification;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.domain.notification.AfterPush.Step;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class AfterPushTest {
    private static AfterPush later(Duration asked, int attempts) {
        return AfterPush.of(PushOutcome.LATER, asked, attempts);
    }

    @Test
    void whatIsSentGoneOrRefusedIsNotTriedAgain() {
        assertThat(AfterPush.of(PushOutcome.SENT, Duration.ZERO, 1).step()).isEqualTo(Step.DONE);
        assertThat(AfterPush.of(PushOutcome.GONE, Duration.ZERO, 1).step()).isEqualTo(Step.REMOVE_PHONE);
        assertThat(AfterPush.of(PushOutcome.REFUSED, Duration.ZERO, 1).step()).isEqualTo(Step.DROP);
    }

    @Test
    void theWaitGrowsWithTheAttemptsAndAfterTheLastItIsGivenUp() {
        int last = AfterPush.WAITS.size();

        assertThat(later(Duration.ZERO, 1)).isEqualTo(new AfterPush(Step.RETRY, Duration.ofSeconds(10)));
        assertThat(later(Duration.ZERO, last)).isEqualTo(new AfterPush(Step.RETRY, Duration.ofHours(24)));
        assertThat(later(Duration.ZERO, last + 1).step()).isEqualTo(Step.GIVE_UP);
    }

    @Test
    void aLongerWaitThatIsAskedForIsTakenUpToADay() {
        assertThat(later(Duration.ofSeconds(9), 1).retryIn()).isEqualTo(Duration.ofSeconds(10));
        assertThat(later(Duration.ofSeconds(11), 1).retryIn()).isEqualTo(Duration.ofSeconds(11));
        assertThat(later(Duration.ofHours(24), 1).retryIn()).isEqualTo(Duration.ofHours(24));
        assertThat(later(Duration.ofHours(25), 1).retryIn()).isEqualTo(Duration.ofHours(24));
    }
}
