package app.reminders.adapter.persistence.account;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.application.account.UserRepository;
import app.reminders.support.TestPostgres;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
class UserRepositoryTest {
    @Autowired
    JdbcClient db;

    @Autowired
    UserRepository users;

    @BeforeEach
    void emptyTables() {
        TestPostgres.emptyTables(db);
    }

    @Test
    void aUserIsFoundByTheEmailInAnyCapitalsAndKeepsThemAsTyped() {
        long id = users.create("Émil@Example.com", "hash-1").orElseThrow();
        var stored = new UserRepository.User(id, "Émil@Example.com", "hash-1", 0);

        assertThat(users.findByEmail("éMIL@example.COM")).contains(stored);
        assertThat(users.findByEmail("emil@example.com")).isEmpty();
        assertThat(users.findEmail(id)).contains("Émil@Example.com");
        assertThat(users.findEmail(id + 1)).isEmpty();
    }

    @Test
    void aTakenEmailInOtherCapitalsStoresNothing() {
        long id = users.create("Émil@example.com", "hash-1").orElseThrow();

        assertThat(users.create("émil@EXAMPLE.com", "hash-2")).isEmpty();

        assertThat(users.findByEmail("émil@example.com"))
                .contains(new UserRepository.User(id, "Émil@example.com", "hash-1", 0));
        assertThat(db.sql("SELECT count(*) FROM users").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void aNewPasswordRaisesTheVersionOfThatUserOnly() {
        long id = users.create("dewi@example.com", "hash-1").orElseThrow();
        long other = users.create("ani@example.com", "hash-1").orElseThrow();

        users.setPassword(id, "hash-2");

        assertThat(users.findByEmail("dewi@example.com"))
                .contains(new UserRepository.User(id, "dewi@example.com", "hash-2", 1));
        assertThat(users.findPasswordVersion(id)).contains(1);
        assertThat(users.findPasswordVersion(other)).contains(0);
        assertThat(users.findPasswordVersion(other + 1)).isEmpty();
        assertThat(users.lock(other + 1)).isFalse();
    }
}
