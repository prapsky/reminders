package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.SignInFailureTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

record UncountSignInFailureQuery(String address, String email) {
    Query build() {
        String sql = "UPDATE %1$s SET %2$s = %2$s - 1 WHERE %3$s = :address AND %4$s = %5$s AND %2$s > 0"
                .formatted(TABLE, FAILURES, ADDRESS, EMAIL, FOLDED_EMAIL);
        return new Query(sql, Map.of("address", address, "email", email));
    }
}
