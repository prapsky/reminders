package app.reminders.adapter.persistence.reminder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import app.reminders.application.reminder.ListParam;
import app.reminders.application.reminder.Paging;
import app.reminders.application.reminder.ReminderPageRepository;
import app.reminders.domain.reminder.Reminder;
import app.reminders.domain.reminder.ReminderInput;
import app.reminders.support.TestPostgres;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest
class ReminderRepositoryTest {
    @Autowired
    JdbcClient db;

    @MockitoSpyBean
    JdbcReminderRepository reminders;

    @Autowired
    ReminderPageRepository pages;

    private long ani;

    @BeforeEach
    void emptyTables() {
        TestPostgres.emptyTables(db);
        ani = user("ani@example.com");
    }

    private long user(String email) {
        return db.sql("INSERT INTO users (email, password_hash) VALUES (:email, 'x') RETURNING id")
                .param("email", email)
                .query(Long.class)
                .single();
    }

    private void insert(long userId, String title, String description) {
        db.sql("""
                INSERT INTO reminders (user_id, title, description, due_at)
                VALUES (:userId, :title, :description, '2027-01-11T02:00:00Z')
                """)
                .param("userId", userId)
                .param("title", title)
                .param("description", description)
                .update();
    }

    @Test
    void aRowIsReadByNameAndOnlyForItsOwner() {
        insert(user("budi@example.com"), "Budi's meeting", null);
        insert(ani, "Pay rent", null);

        assertThat(reminders.count(ani)).isEqualTo(1);
        assertThat(reminders.list(ani, new Paging(100, 0)))
                .containsExactly(new Reminder(2, "Pay rent", null, Instant.parse("2027-01-11T02:00:00Z")));
    }

    @Test
    void aCreatedReminderIsReturnedAsStored() {
        var due = Instant.parse("2027-01-11T02:00:00Z");

        var plain = reminders.create(ani, new ReminderInput("Pay rent", null, due), null).orElseThrow();
        var described = reminders.create(ani, new ReminderInput("Call Mum", "Sunday", due), null).orElseThrow();

        assertThat(plain).isEqualTo(new Reminder(1, "Pay rent", null, due));
        assertThat(described).isEqualTo(new Reminder(2, "Call Mum", "Sunday", due));
        assertThat(reminders.list(ani, new Paging(100, 0))).containsExactly(plain, described);
    }

    @Test
    void theLongestTextsFitAlsoOutsideTheBasicPlane() {
        String key = "\uD83D\uDD11";

        insert(ani, key.repeat(100), key.repeat(1000));

        assertThat(reminders.list(ani, new Paging(100, 0)).getFirst().description()).isEqualTo(key.repeat(1000));
    }

    static Object[][] refused() {
        return new Object[][] {
            {"", null}, {"   ", null}, {"a".repeat(101), null}, {null, null},
            {"a", ""}, {"a", "a".repeat(1001)}
        };
    }

    @ParameterizedTest
    @MethodSource("refused")
    void theDatabaseRefusesWhatTheFieldRulesForbid(String title, String description) {
        assertThatThrownBy(() -> insert(ani, title, description))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingAUserDeletesTheirReminders() {
        insert(ani, "Pay rent", null);

        db.sql("DELETE FROM users WHERE id = :id").param("id", ani).update();

        assertThat(db.sql("SELECT count(*) FROM reminders").query(Long.class).single()).isZero();
    }

    @Test
    void theTotalAndThePageComeFromOneSnapshot() {
        insert(ani, "Pay rent", null);
        doAnswer(call -> {
                    Object total = call.callRealMethod();
                    CompletableFuture.runAsync(() -> insert(ani, "Added meanwhile", null)).join();
                    return total;
                })
                .when(reminders)
                .count(ani);

        var page = pages.findPage(new ListParam(ani, new Paging(100, 0)));

        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items()).extracting(Reminder::title).containsExactly("Pay rent");
    }

    @Test
    void aPageThatStartsAtOrPastTheTotalIsNotAskedFor() {
        insert(ani, "Pay rent", null);

        for (int offset : new int[] {1, 5}) {
            assertThat(pages.findPage(new ListParam(ani, new Paging(100, offset))))
                    .isEqualTo(new ReminderPageRepository.Page(List.of(), 1));
        }

        verify(reminders, never()).list(anyLong(), any());
    }

    @Test
    void oneUsersListIsReadThroughItsIndex() {
        db.sql("""
                INSERT INTO users (email, password_hash)
                SELECT 'user' || n || '@example.com', 'x' FROM generate_series(1, 200) n
                """).update();
        db.sql("""
                INSERT INTO reminders (user_id, title, due_at)
                SELECT u.id, 'r', now() + n * interval '1 minute' FROM users u, generate_series(1, 100) n
                """).update();
        db.sql("ANALYZE reminders").update();
        var query = new ListRemindersQuery(ani).build(new Paging(100, 0));

        String plan = db.sql("EXPLAIN " + query.sql()).params(query.params()).query(String.class).list().stream()
                .collect(Collectors.joining("\n"));

        assertThat(plan).contains("reminders_user_due_idx");
    }

    @Test
    void oneReminderIsFoundAndReplacedOnlyForItsOwner() {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        var later = Instant.parse("2027-01-12T03:30:00Z");
        long budi = user("budi@example.com");
        var mine = reminders.create(ani, new ReminderInput("Pay rent", "Owner", due), null).orElseThrow();
        var budis = reminders.create(budi, new ReminderInput("Meeting", null, due), null).orElseThrow();
        var input = new ReminderInput("Pay bills", null, later);

        assertThat(reminders.find(ani, mine.id())).contains(mine);
        assertThat(reminders.find(ani, budis.id())).isEmpty();
        assertThat(reminders.update(ani, budis.id(), input)).isEmpty();
        assertThat(reminders.update(ani, 99, input)).isEmpty();
        assertThat(reminders.update(ani, mine.id(), input)).contains(new Reminder(mine.id(), "Pay bills", null, later));
        assertThat(reminders.find(ani, mine.id())).contains(new Reminder(mine.id(), "Pay bills", null, later));
        assertThat(reminders.find(budi, budis.id())).contains(budis);
    }

    @Test
    void oneReminderIsDeletedForGoodOnlyByItsOwner() {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        long budi = user("budi@example.com");
        var mine = reminders.create(ani, new ReminderInput("Pay rent", null, due), null).orElseThrow();
        var twin = reminders.create(ani, new ReminderInput("Pay rent", null, due), null).orElseThrow();
        var budis = reminders.create(budi, new ReminderInput("Pay rent", null, due), null).orElseThrow();

        assertThat(reminders.delete(ani, budis.id())).isFalse();
        assertThat(reminders.delete(ani, 99)).isFalse();
        assertThat(reminders.delete(ani, mine.id())).isTrue();
        assertThat(reminders.delete(ani, mine.id())).isFalse();
        assertThat(db.sql("SELECT id FROM reminders ORDER BY id").query(Long.class).list())
                .containsExactly(twin.id(), budis.id());
    }
}
