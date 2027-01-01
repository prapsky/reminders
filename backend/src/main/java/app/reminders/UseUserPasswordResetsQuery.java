package app.reminders;

import static app.reminders.PasswordResetTable.*;

import java.util.Map;

/** Stops every link of the user. */
record UseUserPasswordResetsQuery(long userId) {
    Query build() {
        return new Query(
                "UPDATE %s SET %s = true WHERE %s = :userId".formatted(TABLE, USED, USER_ID),
                Map.of("userId", userId));
    }
}
