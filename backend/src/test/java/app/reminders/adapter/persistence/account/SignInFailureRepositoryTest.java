package app.reminders.adapter.persistence.account;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.application.account.SignInFailureRepository;
import app.reminders.support.TestPostgres;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class SignInFailureRepositoryTest {
    private static final Instant NOW = Instant.parse("2027-01-11T09:00:00Z");
    private static final Instant UNTIL = NOW.plus(Duration.ofMinutes(15));

    @Autowired
    JdbcClient db;

    @Autowired
    SignInFailureRepository failures;

    @Autowired
    TransactionTemplate transaction;

    @BeforeEach
    void emptyTables() {
        TestPostgres.emptyTables(db);
    }

    private List<String> stored() {
        return db.sql("SELECT address || ' ' || email || ' ' || failures FROM sign_in_failures ORDER BY 1")
                .query(String.class)
                .list();
    }

    @Test
    void countsUpInOneRowToTheLimitAndStartsAgainOnceExpired() {
        Instant later = NOW.plusSeconds(60);

        assertThat(failures.count("a", "Émil@x", 2, NOW, UNTIL)).isTrue();
        assertThat(failures.expiresAt("a", "émil@x")).isEqualTo(UNTIL);
        assertThat(failures.count("a", "ÉMIL@X", 2, later, later.plusSeconds(900))).isTrue();
        assertThat(failures.count("a", "émil@x", 2, later, later.plusSeconds(999))).isFalse();
        assertThat(failures.expiresAt("a", "émil@x")).isEqualTo(later.plusSeconds(900));
        assertThat(stored()).containsExactly("a émil@x 2");

        Instant expired = later.plusSeconds(900);
        assertThat(failures.count("a", "émil@x", 2, expired, expired.plusSeconds(900))).isTrue();
        assertThat(stored()).containsExactly("a émil@x 1");
    }

    @Test
    void uncountAndForgetTouchOnlyTheirRowAndTheCountStaysAtZeroOrMore() {
        failures.count("a", "x", 5, NOW, UNTIL);
        failures.count("a", "y", 5, NOW, UNTIL);
        failures.count("b", "x", 5, NOW, UNTIL);

        failures.uncount("a", "X");
        failures.uncount("a", "x");
        failures.uncount("a", "nobody");
        failures.forget("b", "X");
        failures.forget("b", "nobody");

        assertThat(stored()).containsExactly("a x 0", "a y 1");
    }

    @Test
    void theCleanUpDeletesExpiredRowsAndSkipsOnesAnotherRequestHolds() {
        failures.count("a", "held", 5, NOW, UNTIL);
        failures.count("a", "old", 5, NOW, UNTIL);
        failures.count("a", "new", 5, NOW, UNTIL.plusSeconds(1));

        transaction.executeWithoutResult(status -> {
            failures.uncount("a", "held");
            CompletableFuture.runAsync(() -> failures.deleteExpired(UNTIL))
                    .orTimeout(10, TimeUnit.SECONDS)
                    .join();
        });

        assertThat(stored()).containsExactly("a held 0", "a new 1");
    }
}
