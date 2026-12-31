package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class UserQueryTest {
    @Test
    void aUserIsFoundByEmailWithTheFoldingOfTheUniqueIndex() {
        assertThat(new FindUserByEmailQuery("a@b.c").build()).isEqualTo(new Query(
                "SELECT id, email, password_hash FROM users\n"
                        + "WHERE lower(email COLLATE pg_c_utf8) = lower(CAST(:email AS text) COLLATE pg_c_utf8)\n",
                Map.of("email", "a@b.c")));
    }

    @Test
    void anEmailIsReadByTheUsersId() {
        assertThat(new FindUserEmailQuery(7).build())
                .isEqualTo(new Query("SELECT email FROM users WHERE id = :id", Map.of("id", 7L)));
    }

    @Test
    void aUserIsInsertedUnlessTheEmailIsTaken() {
        assertThat(new InsertUserQuery("a@b.c", "hash").build()).isEqualTo(new Query(
                "INSERT INTO users (email, password_hash) VALUES (:email, :passwordHash)\n"
                        + "ON CONFLICT DO NOTHING RETURNING id\n",
                Map.of("email", "a@b.c", "passwordHash", "hash")));
    }
}
