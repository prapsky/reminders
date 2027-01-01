package app.reminders;

import static app.reminders.UserTable.*;

import java.util.Map;

/** A new password, and with it a new version: sessions of the old one count no more. */
record SetPasswordQuery(long userId, String passwordHash) {
    Query build() {
        String sql = "UPDATE %1$s SET %2$s = :passwordHash, %3$s = %3$s + 1 WHERE %4$s = :userId"
                .formatted(TABLE, PASSWORD_HASH, PASSWORD_VERSION, ID);
        return new Query(sql, Map.of("userId", userId, "passwordHash", passwordHash));
    }
}
