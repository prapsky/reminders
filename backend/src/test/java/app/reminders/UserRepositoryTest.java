package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The users table and its repository, on PostgreSQL. */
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
        var stored = new UserRepository.User(id, "Émil@Example.com", "hash-1");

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
                .contains(new UserRepository.User(id, "Émil@example.com", "hash-1"));
        assertThat(db.sql("SELECT count(*) FROM users").query(Long.class).single()).isEqualTo(1);
    }
}
