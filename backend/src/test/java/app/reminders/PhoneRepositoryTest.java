package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class PhoneRepositoryTest {
    @Autowired
    JdbcClient db;

    @MockitoSpyBean
    PhoneRepository phones;

    @Autowired
    PhoneService service;

    @Autowired
    TransactionTemplate transaction;

    @BeforeEach
    void twoSessions() {
        TestPostgres.emptyTables(db);
        // users 1 to 3: a session of a user who is not there does not stay
        db.sql("INSERT INTO users (email, password_hash) SELECT n || '@example.com', 'x' FROM generate_series(1, 3) n")
                .update();
        for (String n : List.of("1", "2")) {
            db.sql("INSERT INTO spring_session VALUES (:key, :id, 0, 0, 100, 9999999999999, :n)")
                    .param("key", "key-" + n).param("id", "id-" + n).param("n", n)
                    .update();
        }
    }

    private static PushSubscription phone(String endpoint) {
        return new PushSubscription(endpoint, "p", "a");
    }

    private List<String> stored() {
        return db.sql("SELECT trim(session_primary_id) || ' ' || endpoint FROM phones ORDER BY 1")
                .query(String.class)
                .list();
    }

    @Test
    void aSessionIsHeldByItsIdAndAnUnknownIdIsEmpty() {
        transaction.executeWithoutResult(status -> {
            assertThat(new SessionRepository(db).hold("id-1")).map(String::strip).contains("key-1");
            assertThat(new SessionRepository(db).hold("key-1")).isEmpty();
        });
    }

    @Test
    void deleteTakesTheSessionsPhoneAndTheEndpointsAndNoOther() {
        db.sql("INSERT INTO spring_session VALUES ('key-3', 'id-3', 0, 0, 100, 9999999999999, '3')").update();
        phones.insert("key-1", phone("a"));
        phones.insert("key-2", phone("b"));
        phones.insert("key-3", phone("c"));

        phones.delete("key-1", "b");

        assertThat(stored()).containsExactly("key-3 c");
    }

    @Test
    void theTableAllowsOnePhonePerSessionAndOneSessionPerEndpoint() {
        phones.insert("key-1", phone("a"));

        assertThatThrownBy(() -> phones.insert("key-1", phone("b"))).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> phones.insert("key-2", phone("a"))).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> phones.insert("no-session", phone("c")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aSessionThatHasEndedSavesNothingAndReplacesNothing() {
        phones.insert("key-1", phone("a"));

        assertThatThrownBy(() -> service.save("ended", phone("a"))).isInstanceOf(Refusal.SessionEnded.class);

        assertThat(stored()).containsExactly("key-1 a");
    }

    @Test
    void theOldPhoneStaysWhenTheNewOneCannotBeStored() {
        phones.insert("key-1", phone("a"));
        var unstorable = new PushSubscription("a", "\u0000", "a"); // PostgreSQL holds no U+0000

        assertThatThrownBy(() -> service.save("id-2", unstorable)).isInstanceOf(DataIntegrityViolationException.class);

        assertThat(stored()).containsExactly("key-1 a");
    }
}
