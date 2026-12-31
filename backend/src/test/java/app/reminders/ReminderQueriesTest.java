package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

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
}
