package app.loadtest;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * What reached the phones. firstMillis and lastMillis count from the due moment, null when nothing arrived; waiting is
 * what the database still had to send when the run stopped.
 */
record Tally(int phones, int messages, int reached, int more, int missing, Long firstMillis, Long lastMillis,
        int waiting) {
    static final Duration LIMIT = Duration.ofSeconds(60);

    /** @param arrivals for each phone, when each of its messages arrived */
    static Tally of(Instant due, List<List<Instant>> arrivals, int waiting) {
        var times = arrivals.stream().flatMap(List::stream).map(at -> Duration.between(due, at).toMillis()).toList();
        int reached = (int) arrivals.stream().filter(phone -> !phone.isEmpty()).count();
        int more = (int) arrivals.stream().filter(phone -> phone.size() > 1).count();
        return new Tally(arrivals.size(), times.size(), reached, more, arrivals.size() - reached,
                times.stream().min(Long::compare).orElse(null), times.stream().max(Long::compare).orElse(null),
                waiting);
    }

    /** Every phone exactly once, none before the due moment, all within the limit, and nothing left to send. */
    boolean passed() {
        return missing == 0 && more == 0 && waiting == 0 && firstMillis != null && firstMillis >= 0
                && lastMillis <= LIMIT.toMillis();
    }
}
