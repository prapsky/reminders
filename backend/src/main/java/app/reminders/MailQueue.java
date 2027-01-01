package app.reminders;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Mails that are sent after the reply: two at a time, {@value #WAITING} more waiting, and beyond that dropped, so
 * that a slow or dead mail server holds up no request and fills no memory. Kept in memory only: what is waiting when
 * the server stops is not sent, and the user asks again.
 */
@Component
public class MailQueue {
    static final int SENDING = 2;
    static final int WAITING = 100;
    private static final Logger log = LoggerFactory.getLogger(MailQueue.class);

    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(SENDING, SENDING, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(WAITING), Thread.ofPlatform().name("mail-", 0).daemon().factory());
    private final AtomicInteger pending = new AtomicInteger();

    /** A failure is logged by its kind only: a message can hold an address. */
    void submit(Runnable mail) {
        pending.incrementAndGet();
        try {
            workers.execute(() -> {
                try {
                    mail.run();
                } catch (MailNotSentException e) {
                    log.warn(e.getMessage()); // says the kind of failure only
                } catch (RuntimeException e) {
                    log.error("The mail was not sent: {}", e.getClass().getSimpleName());
                } finally {
                    pending.decrementAndGet();
                }
            });
        } catch (RejectedExecutionException e) {
            pending.decrementAndGet();
            log.warn("The mail was not sent: too many are waiting");
        }
    }

    /** Mails being sent or waiting. Tests wait for 0 before they look at what arrived. */
    public int pending() {
        return pending.get();
    }

    @PreDestroy
    void stop() {
        int dropped = workers.shutdownNow().size();
        if (dropped > 0) {
            log.warn("{} waiting mails were not sent: the server is stopping", dropped);
        }
    }
}
