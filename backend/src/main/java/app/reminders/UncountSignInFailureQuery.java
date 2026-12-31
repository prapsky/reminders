package app.reminders;

import static app.reminders.SignInFailureTable.*;

import java.util.Map;

/** Takes one attempt back; never below zero. */
record UncountSignInFailureQuery(String address, String email) {
    Query build() {
        String sql = "UPDATE %1$s SET %2$s = %2$s - 1 WHERE %3$s = :address AND %4$s = %5$s AND %2$s > 0"
                .formatted(TABLE, FAILURES, ADDRESS, EMAIL, FOLDED_EMAIL);
        return new Query(sql, Map.of("address", address, "email", email));
    }
}
