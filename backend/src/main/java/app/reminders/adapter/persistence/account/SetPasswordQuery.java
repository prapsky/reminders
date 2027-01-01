package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.UserTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

record SetPasswordQuery(long userId, String passwordHash) {
    Query build() {
        String sql = "UPDATE %1$s SET %2$s = :passwordHash, %3$s = %3$s + 1 WHERE %4$s = :userId"
                .formatted(TABLE, PASSWORD_HASH, PASSWORD_VERSION, ID);
        return new Query(sql, Map.of("userId", userId, "passwordHash", passwordHash));
    }
}
