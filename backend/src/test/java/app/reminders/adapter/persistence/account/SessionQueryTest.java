package app.reminders.adapter.persistence.account;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.adapter.persistence.Query;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SessionQueryTest {
    @Test
    void theSessionIsFoundByItsIdAndHeld() {
        assertThat(new HoldSessionQuery("s-1").build()).isEqualTo(new Query(
                "SELECT primary_id FROM spring_session WHERE session_id = :sessionId FOR KEY SHARE",
                Map.of("sessionId", "s-1")));
    }
}
