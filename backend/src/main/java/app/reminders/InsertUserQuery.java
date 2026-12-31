package app.reminders;

import static app.reminders.UserTable.*;

import java.util.Map;

/** No row comes back when the email is taken: the unique index decides, also in a race. */
record InsertUserQuery(String email, String passwordHash) {
    Query build() {
        String sql = """
                INSERT INTO %s (%s, %s) VALUES (:email, :passwordHash)
                ON CONFLICT DO NOTHING RETURNING %s
                """.formatted(TABLE, EMAIL, PASSWORD_HASH, ID);
        return new Query(sql, Map.of("email", email, "passwordHash", passwordHash));
    }
}
