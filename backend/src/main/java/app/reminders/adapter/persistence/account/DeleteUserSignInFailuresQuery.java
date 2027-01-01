package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.SignInFailureTable.*;

import app.reminders.adapter.persistence.Query;
import app.reminders.adapter.persistence.table.UserTable;
import java.util.Map;

record DeleteUserSignInFailuresQuery(long userId) {
    Query build() {
        String sql = "DELETE FROM %s WHERE %s = (SELECT lower(%s COLLATE pg_c_utf8) FROM %s WHERE %s = :userId)"
                .formatted(TABLE, EMAIL, UserTable.EMAIL, UserTable.TABLE, UserTable.ID);
        return new Query(sql, Map.of("userId", userId));
    }
}
