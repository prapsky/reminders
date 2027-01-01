package app.reminders.adapter.persistence.reminder;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.adapter.persistence.Query;
import app.reminders.application.reminder.Paging;
import app.reminders.domain.reminder.ReminderInput;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReminderQueryTest {
    @Test
    void thePageAndTheTotalShareTheOwnerFilter() {
        assertThat(new ListRemindersQuery(7).buildCount())
                .isEqualTo(new Query(
                        "SELECT count(*) FROM reminders WHERE user_id = :userId", Map.of("userId", 7L)));
        assertThat(new ListRemindersQuery(7).build(new Paging(2, 4)))
                .isEqualTo(new Query(
                        "SELECT id, title, description, due_at FROM reminders WHERE user_id = :userId"
                                + " ORDER BY due_at, id LIMIT :limit OFFSET :offset",
                        Map.of("userId", 7L, "limit", 2, "offset", 4)));
    }

    @Test
    void anInsertBindsTheOwnerAndEveryFieldAndARepeatedRequestReplacesThem() {
        var due = Instant.parse("2027-01-11T02:00:00Z");
        var params = new HashMap<String, Object>();
        params.put("userId", 7L);
        params.put("title", "Pay rent");
        params.put("description", null);
        params.put("dueAt", due.atOffset(ZoneOffset.UTC));
        var requestId = UUID.fromString("0f8b6c1e-2d4a-4b7f-9a3e-5c1d2e3f4a5b");
        params.put("requestId", requestId);

        assertThat(new InsertReminderQuery(7, new ReminderInput("Pay rent", null, due), requestId).build())
                .isEqualTo(new Query(
                        """
                        INSERT INTO reminders (user_id, title, description, due_at, request_id)
                        SELECT id, :title, :description, :dueAt, :requestId FROM users WHERE id = :userId FOR KEY SHARE
                        ON CONFLICT (user_id, request_id) WHERE request_id IS NOT NULL DO UPDATE
                        SET title = EXCLUDED.title, description = EXCLUDED.description, due_at = EXCLUDED.due_at
                        RETURNING id, title, description, due_at""",
                        params));
    }

    @Test
    void oneReminderIsReadOnlyForItsOwner() {
        assertThat(new FindReminderQuery(7, 9).build())
                .isEqualTo(new Query(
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

        assertThat(new UpdateReminderQuery(7, 9, new ReminderInput("Pay rent", null, due)).build())
                .isEqualTo(new Query(
                        "UPDATE reminders SET title = :title, description = :description, due_at = :dueAt"
                                + " WHERE user_id = :userId AND id = :id"
                                + " RETURNING id, title, description, due_at",
                        params));
    }

    @Test
    void aDeleteRemovesTheRowOnlyForItsOwner() {
        assertThat(new DeleteReminderQuery(7, 9).build())
                .isEqualTo(new Query(
                        "DELETE FROM reminders WHERE user_id = :userId AND id = :id", Map.of("userId", 7L, "id", 9L)));
    }

    @Test
    void allRemindersOfOneUserAreLocked() {
        assertThat(new LockRemindersQuery(7).build()).isEqualTo(
                new Query("SELECT id FROM reminders WHERE user_id = :userId FOR UPDATE", Map.of("userId", 7L)));
    }
}
