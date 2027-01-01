package app.reminders;

import static app.reminders.SignInFailureTable.*;

import java.util.Map;

/** The failed sign-ins of the user's email, from every address. Before the user is deleted. */
record DeleteUserSignInFailuresQuery(long userId) {
    Query build() {
        String sql = "DELETE FROM %s WHERE %s = (SELECT lower(%s COLLATE pg_c_utf8) FROM %s WHERE %s = :userId)"
                .formatted(TABLE, EMAIL, UserTable.EMAIL, UserTable.TABLE, UserTable.ID);
        return new Query(sql, Map.of("userId", userId));
    }
}
