package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.UserTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

record InsertUserQuery(String email, String passwordHash) {
    Query build() {
        String sql = """
                INSERT INTO %s (%s, %s) VALUES (:email, :passwordHash)
                ON CONFLICT DO NOTHING RETURNING %s
                """.formatted(TABLE, EMAIL, PASSWORD_HASH, ID);
        return new Query(sql, Map.of("email", email, "passwordHash", passwordHash));
    }
}
