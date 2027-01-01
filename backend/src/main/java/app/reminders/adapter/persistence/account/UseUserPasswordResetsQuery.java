package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.PasswordResetTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

record UseUserPasswordResetsQuery(long userId) {
    Query build() {
        return new Query(
                "UPDATE %s SET %s = true WHERE %s = :userId".formatted(TABLE, USED, USER_ID),
                Map.of("userId", userId));
    }
}
