package app.reminders.adapter.persistence.account;

import static app.reminders.adapter.persistence.table.SignInFailureTable.*;

import app.reminders.adapter.persistence.Query;
import java.util.Map;

record FindSignInFailureExpiryQuery(String address, String email) {
    Query build() {
        String sql = "SELECT %s FROM %s WHERE %s = :address AND %s = %s"
                .formatted(EXPIRES_AT, TABLE, ADDRESS, EMAIL, FOLDED_EMAIL);
        return new Query(sql, Map.of("address", address, "email", email));
    }
}
