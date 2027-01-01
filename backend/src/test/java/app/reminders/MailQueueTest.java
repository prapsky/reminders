package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class MailQueueTest {
    private final MailQueue queue = new MailQueue();
    private final CountDownLatch mailServerAnswers = new CountDownLatch(1);
    private final AtomicInteger sent = new AtomicInteger();

    private void slow() {
        queue.submit(() -> {
            try {
                mailServerAnswers.await();
                sent.incrementAndGet();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private void idle() throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (queue.pending() > 0) {
            assertThat(System.nanoTime()).isLessThan(deadline);
            Thread.sleep(5);
        }
    }

    @Test
    void submittingNeverWaitsAndWhatIsOverTheRoomIsDropped(CapturedOutput output) throws Exception {
        for (int i = 0; i < 150; i++) {
            slow();
        }

        assertThat(queue.pending()).isEqualTo(102); // 2 being sent, 100 waiting
        assertThat(output).contains("The mail was not sent: too many are waiting");
        mailServerAnswers.countDown();
        idle();
        assertThat(sent).hasValue(102);
        queue.stop();
    }

    @Test
    void aFailureIsLoggedByItsKindAndTheNextMailStillGoes(CapturedOutput output) throws Exception {
        mailServerAnswers.countDown();
        queue.submit(() -> {
            throw new MailNotSentException("ConnectException");
        });
        queue.submit(() -> {
            throw new IllegalStateException("dewi@example.com");
        });
        slow();

        idle();

        assertThat(sent).hasValue(1);
        assertThat(output)
                .contains("The mail was not sent: ConnectException", "The mail was not sent: IllegalStateException")
                .doesNotContain("dewi@");
        queue.stop();
    }

    @Test
    void stoppingDropsWhatIsWaitingAndSaysHowMany(CapturedOutput output) throws Exception {
        for (int i = 0; i < 5; i++) {
            slow();
        }

        queue.stop();

        assertThat(output).contains("3 waiting mails were not sent: the server is stopping");
        assertThat(sent).hasValue(0);
        assertThat(mailServerAnswers.await(0, TimeUnit.SECONDS)).isFalse();
    }
}
