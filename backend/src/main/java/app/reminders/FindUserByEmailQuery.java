package app.reminders;

import static app.reminders.UserTable.*;

import java.util.Map;

/** Capitals make no difference: the folding of the unique index on users, so that the index is used. */
record FindUserByEmailQuery(String email) {
    Query build() {
        String sql = """
                SELECT %s FROM %s
                WHERE lower(%s COLLATE pg_c_utf8) = lower(CAST(:email AS text) COLLATE pg_c_utf8)
                """.formatted(COLUMNS, TABLE, EMAIL);
        return new Query(sql, Map.of("email", email));
    }
}
