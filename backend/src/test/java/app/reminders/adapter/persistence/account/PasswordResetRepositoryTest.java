package app.reminders.adapter.persistence.account;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.application.account.PasswordResetRepository;
import app.reminders.application.account.ResetRequestRepository;
import app.reminders.application.account.UserRepository;
import app.reminders.support.TestPostgres;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
class PasswordResetRepositoryTest {
    private static final Instant NOW = Instant.parse("2027-01-11T09:00:00Z");
    private static final Instant LATER = NOW.plusSeconds(3600);

    @Autowired
    JdbcClient db;

    @Autowired
    UserRepository users;

    @Autowired
    PasswordResetRepository links;

    @Autowired
    ResetRequestRepository requests;

    private long dewi;

    @BeforeEach
    void oneUser() {
        TestPostgres.emptyTables(db);
        dewi = users.create("dewi@example.com", "hash").orElseThrow();
    }

    private static byte[] hash(int number) {
        return new byte[] {(byte) number};
    }

    @Test
    void aLinkIsFoundAndUsedUntilItExpiresAndOnlyOnce() {
        assertThat(links.create(hash(1), dewi, NOW, LATER, 3)).isTrue();

        assertThat(links.findUser(hash(1), NOW)).contains(dewi);
        assertThat(links.findUser(hash(2), NOW)).isEmpty();
        assertThat(links.findUser(hash(1), LATER)).isEmpty();
        assertThat(links.use(hash(1), LATER)).isFalse();
        assertThat(links.use(hash(1), NOW)).isTrue();
        assertThat(links.use(hash(1), NOW)).isFalse();
        assertThat(links.findUser(hash(1), NOW)).isEmpty();
    }

    @Test
    void theLimitCountsTheLinksThatHaveNotExpiredAlsoUsedOnes() {
        assertThat(links.create(hash(1), dewi, NOW, LATER, 2)).isTrue();
        assertThat(links.create(hash(2), dewi, NOW, LATER, 2)).isTrue();
        links.useAll(dewi);

        assertThat(links.findUser(hash(2), NOW)).isEmpty();
        assertThat(links.create(hash(3), dewi, NOW, LATER, 2)).isFalse();
        links.deleteExpired(LATER);
        assertThat(links.create(hash(3), dewi, LATER, LATER.plusSeconds(3600), 2)).isTrue();
        assertThat(db.sql("SELECT count(*) FROM password_resets").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void requestsAreCountedPerAddressAndExpiredOnesDeleted() {
        assertThat(requests.count("10.0.0.1", NOW, LATER, 1)).isTrue();
        assertThat(requests.count("10.0.0.1", NOW, LATER, 1)).isFalse();
        assertThat(requests.count("10.0.0.2", NOW, LATER, 1)).isTrue();

        requests.deleteExpired(NOW);
        assertThat(requests.count("10.0.0.1", NOW, LATER, 1)).isFalse();
        requests.deleteExpired(LATER);

        assertThat(db.sql("SELECT count(*) FROM password_reset_requests").query(Long.class).single()).isZero();
    }
}
