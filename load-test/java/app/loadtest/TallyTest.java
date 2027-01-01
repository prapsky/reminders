package app.loadtest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class TallyTest {
    private static final Instant DUE = Instant.parse("2027-01-11T09:00:00Z");

    private static List<Instant> at(long... millisAfterDue) {
        return java.util.Arrays.stream(millisAfterDue).mapToObj(DUE::plusMillis).toList();
    }

    @Test
    void passesWhenEveryPhoneGotOneInTime() {
        var tally = Tally.of(DUE, List.of(at(500), at(60_000)), 0);

        assertEquals(new Tally(2, 2, 2, 0, 0, 500L, 60_000L, 0), tally);
        assertTrue(tally.passed());
    }

    @Test
    void countsMissingAndMoreThanOnce() {
        var tally = Tally.of(DUE, List.of(at(900, 31_000), at(), at(200), at()), 2);

        assertEquals(new Tally(4, 3, 2, 1, 2, 200L, 31_000L, 2), tally);
        assertFalse(tally.passed());
    }

    @Test
    void nothingArrivedHasNoTimes() {
        var tally = Tally.of(DUE, List.of(at()), 1);

        assertEquals(new Tally(1, 0, 0, 0, 1, null, null, 1), tally);
        assertFalse(tally.passed());
    }

    @Test
    void failsOnASecondCopyALateOneAnEarlyOneOrOneStillToSend() {
        assertFalse(Tally.of(DUE, List.of(at(100, 200)), 0).passed());
        assertFalse(Tally.of(DUE, List.of(at(60_001)), 0).passed());
        assertFalse(Tally.of(DUE, List.of(at(-1)), 0).passed());
        assertFalse(Tally.of(DUE, List.of(at(100)), 1).passed());
    }
}
