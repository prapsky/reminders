package app.reminders;

import static app.reminders.SignInFailureTable.*;

import java.util.Map;

record ForgetSignInFailuresQuery(String address, String email) {
    Query build() {
        String sql = "DELETE FROM %s WHERE %s = :address AND %s = %s"
                .formatted(TABLE, ADDRESS, EMAIL, FOLDED_EMAIL);
        return new Query(sql, Map.of("address", address, "email", email));
    }
}
