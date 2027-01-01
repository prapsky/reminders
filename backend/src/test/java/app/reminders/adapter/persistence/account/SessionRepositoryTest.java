package app.reminders.adapter.persistence.account;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.support.TestPostgres;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class SessionRepositoryTest {
    @Autowired
    JdbcClient db;

    @Autowired
    TransactionTemplate transaction;

    @BeforeEach
    void oneSession() {
        TestPostgres.emptyTables(db);
        db.sql("INSERT INTO users (email, password_hash) VALUES ('a@example.com', 'x')").update(); // a session needs its user
        db.sql("INSERT INTO spring_session VALUES ('key-1', 'id-1', 0, 0, 100, 9999999999999, '1')").update();
    }

    @Test
    void aSessionIsHeldByItsIdAndAnUnknownIdIsEmpty() {
        transaction.executeWithoutResult(status -> {
            assertThat(new JdbcSessionRepository(db).hold("id-1")).map(String::strip).contains("key-1");
            assertThat(new JdbcSessionRepository(db).hold("key-1")).isEmpty();
        });
    }
}
