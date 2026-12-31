package app.reminders;

import static app.reminders.SignInFailureTable.*;

import java.util.Map;

record FindSignInFailureExpiryQuery(String address, String email) {
    Query build() {
        String sql = "SELECT %s FROM %s WHERE %s = :address AND %s = %s"
                .formatted(EXPIRES_AT, TABLE, ADDRESS, EMAIL, FOLDED_EMAIL);
        return new Query(sql, Map.of("address", address, "email", email));
    }
}
