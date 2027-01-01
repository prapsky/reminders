package app.reminders;

import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Sends the notifications that are due. A due reminder first becomes one delivery per phone; a delivery is then claimed
 * for a while, sent with no transaction open, and deleted or given a later time. A sender that dies leaves its claims
 * to run out, so the message is sent again, with the same tag. Never {@code @Transactional}: every statement commits on
 * its own.
 */
@Service
public class Sender {
    /** How long a claim lasts. Longer than a send can take, and short enough to make up a crash within a minute. */
    static final Duration CLAIM = Duration.ofSeconds(30);
    /** The waits before the second attempt, the third, and so on; after the last, about two days in, it is given up. */
    static final List<Duration> WAITS = List.of(Duration.ofSeconds(10), Duration.ofSeconds(30), Duration.ofMinutes(1),
            Duration.ofMinutes(5), Duration.ofMinutes(15), Duration.ofHours(1), Duration.ofHours(3),
            Duration.ofHours(6), Duration.ofHours(12), Duration.ofHours(24));
    private static final Duration LONGEST_WAIT = Duration.ofHours(24);
    private static final int REMINDERS_AT_ONCE = 1000;
    private static final Logger log = LoggerFactory.getLogger(Sender.class);

    private final DeliveryRepository deliveries;
    private final PhoneRepository phones;
    private final PushClient push;
    private final Clock clock;
    private final int most;
    private final int mostPerHost;
    private final int claimAtOnce;
    private final Semaphore free;
    final Map<String, Integer> sending = new ConcurrentHashMap<>();
    private final Map<String, Integer> failures = new ConcurrentHashMap<>();
    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private volatile boolean closing;

    /**
     * 200 sends at once. A host that already has 75 gets no more claimed, so one that hangs leaves room for the others
     * and, with claims of 25, none ever has more than 99: under the 100 streams a push service's connection allows.
     */
    @Autowired
    Sender(DeliveryRepository deliveries, PhoneRepository phones, PushClient push, Clock clock) {
        this(deliveries, phones, push, clock, 200, 75, 25);
    }

    Sender(DeliveryRepository deliveries, PhoneRepository phones, PushClient push, Clock clock, int most,
            int mostPerHost, int claimAtOnce) {
        this.deliveries = deliveries;
        this.phones = phones;
        this.push = push;
        this.clock = clock;
        this.most = most;
        this.mostPerHost = mostPerHost;
        this.claimAtOnce = claimAtOnce;
        this.free = new Semaphore(most);
    }

    /**
     * Sends everything that is due by the clock, and returns when nothing is ready and every send of this sender has
     * been answered and recorded. What is to be tried again later stays for a later call.
     */
    public synchronized void sendDue() {
        try {
            while (!closing) {
                while (deliveries.queueDue(clock.instant(), REMINDERS_AT_ONCE) == REMINDERS_AT_ONCE) {}
                free.acquire(); // waits while every place is taken
                int room = 1 + free.drainPermits();
                free.release(room);
                var busy = sending.entrySet().stream()
                        .filter(host -> host.getValue() >= mostPerHost)
                        .map(Map.Entry::getKey)
                        .toList();
                var now = clock.instant();
                var claimed = deliveries.claim(now, now.plus(CLAIM), Math.min(room, claimAtOnce), busy);
                for (Delivery delivery : claimed) {
                    start(delivery);
                }
                if (claimed.isEmpty()) {
                    if (room == most) { // nothing was under way while looking
                        return;
                    }
                    report();
                    // until one more send has ended, which may make room for its host; and at most a second
                    if (free.tryAcquire(room + 1, 1, TimeUnit.SECONDS)) {
                        free.release(room + 1);
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // shutting down
        } finally {
            report();
        }
    }

    private void start(Delivery delivery) throws InterruptedException {
        free.acquire();
        sending.merge(delivery.host(), 1, Integer::sum);
        workers.execute(() -> {
            try {
                deliver(delivery);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); // the claim runs out and it is sent again
            } catch (RuntimeException e) {
                // the same: the claim runs out. The class only, as a message may hold private values
                failures.merge("error: " + e.getClass().getSimpleName() + " at " + delivery.host(), 1, Integer::sum);
            } finally {
                sending.computeIfPresent(delivery.host(), (host, count) -> count == 1 ? null : count - 1);
                free.release();
            }
        });
    }

    private void deliver(Delivery delivery) throws InterruptedException {
        // looked up now, not with the claim: the reminder, its time and the phone's session may have changed since
        var notification = deliveries.find(delivery, clock.instant()).orElse(null);
        if (notification == null) {
            deliveries.delete(delivery);
            return;
        }
        String tag = "reminder-" + delivery.reminderId() + "-" + delivery.dueAt().getEpochSecond();
        var reply = push.send(notification.phone(),
                WebPush.message(notification.title(), notification.description(), tag));
        switch (reply.outcome()) {
            case SENT -> deliveries.delete(delivery);
            case GONE -> {
                failed(reply, delivery, "phone removed");
                if (phones.deleteGone(delivery.session(), notification.phone().endpoint())) {
                    deliveries.delete(delivery);
                } else {
                    deliveries.retry(delivery, clock.instant()); // the phone subscribed anew meanwhile
                }
            }
            case LATER -> {
                if (delivery.attempts() > WAITS.size()) {
                    failed(reply, delivery, "given up");
                    deliveries.delete(delivery);
                } else {
                    failed(reply, delivery, "to be tried again");
                    var wait = WAITS.get(delivery.attempts() - 1);
                    if (reply.retryAfter().compareTo(wait) > 0) {
                        wait = reply.retryAfter().compareTo(LONGEST_WAIT) > 0 ? LONGEST_WAIT : reply.retryAfter();
                    }
                    deliveries.retry(delivery, clock.instant().plus(wait));
                }
            }
            case REFUSED -> {
                failed(reply, delivery, "not sent");
                deliveries.delete(delivery);
            }
        }
    }

    private void failed(PushClient.Reply reply, Delivery delivery, String result) {
        failures.merge(reply.kind() + " at " + delivery.host() + ", " + result, 1, Integer::sum);
    }

    /** How many, which kind, which host: never a phone or a reminder. */
    private void report() {
        new TreeMap<>(failures).keySet().forEach(what -> {
            Integer count = failures.remove(what);
            if (count != null) {
                log.warn("Notifications not delivered: {} x {}", count, what);
            }
        });
    }

    @PreDestroy
    void close() {
        closing = true;
        workers.close(); // waits for the sends under way, each at most the push client's time limit
    }
}
