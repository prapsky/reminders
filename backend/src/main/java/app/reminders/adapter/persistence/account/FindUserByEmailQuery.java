package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.UserTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

/** Folds capitals as the unique index on users does, so that the index is used. */
record FindUserByEmailQuery(String email) {
    Query build() {
        String sql = """
                SELECT %s FROM %s
                WHERE lower(%s COLLATE pg_c_utf8) = lower(CAST(:email AS text) COLLATE pg_c_utf8)
                """.formatted(COLUMNS, TABLE, EMAIL);
        return new Query(sql, Map.of("email", email));
    }
}
