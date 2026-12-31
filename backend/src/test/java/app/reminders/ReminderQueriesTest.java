package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReminderQueriesTest {
    @Test
    void thePageAndTheTotalShareTheOwnerFilter() {
        assertThat(ReminderQueries.count(7))
                .isEqualTo(new ReminderQueries.Query(
                        "SELECT count(*) FROM reminders WHERE user_id = :userId", Map.of("userId", 7L)));
        assertThat(ReminderQueries.list(7, new Paging(2, 4)))
                .isEqualTo(new ReminderQueries.Query(
                        "SELECT id, title, description, due_at FROM reminders WHERE user_id = :userId"
                                + " ORDER BY due_at, id LIMIT :limit OFFSET :offset",
                        Map.of("userId", 7L, "limit", 2, "offset", 4)));
    }

    @Test
    void anInsertBindsTheOwnerAndEveryField() {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        var params = new HashMap<String, Object>();
        params.put("userId", 7L);
        params.put("title", "Pay rent");
        params.put("description", null);
        params.put("dueAt", due.atOffset(ZoneOffset.UTC));

        assertThat(ReminderQueries.insert(7, new ReminderInput("Pay rent", null, due)))
                .isEqualTo(new ReminderQueries.Query(
                        "INSERT INTO reminders (user_id, title, description, due_at)"
                                + " VALUES (:userId, :title, :description, :dueAt)"
                                + " RETURNING id, title, description, due_at",
                        params));
    }

    @Test
    void oneReminderIsReadOnlyForItsOwner() {
        assertThat(ReminderQueries.find(7, 9))
                .isEqualTo(new ReminderQueries.Query(
                        "SELECT id, title, description, due_at FROM reminders WHERE user_id = :userId AND id = :id",
                        Map.of("userId", 7L, "id", 9L)));
    }

    @Test
    void anUpdateReplacesEveryFieldOnlyForItsOwner() {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        var params = new HashMap<String, Object>();
        params.put("userId", 7L);
        params.put("id", 9L);
        params.put("title", "Pay rent");
        params.put("description", null);
        params.put("dueAt", due.atOffset(ZoneOffset.UTC));

        assertThat(ReminderQueries.update(7, 9, new ReminderInput("Pay rent", null, due)))
                .isEqualTo(new ReminderQueries.Query(
                        "UPDATE reminders SET title = :title, description = :description, due_at = :dueAt"
                                + " WHERE user_id = :userId AND id = :id"
                                + " RETURNING id, title, description, due_at",
                        params));
    }

    @Test
    void aDeleteRemovesTheRowOnlyForItsOwner() {
        assertThat(ReminderQueries.delete(7, 9))
                .isEqualTo(new ReminderQueries.Query(
                        "DELETE FROM reminders WHERE user_id = :userId AND id = :id", Map.of("userId", 7L, "id", 9L)));
    }
}
