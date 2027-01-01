package app.reminders.adapter.persistence.account;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.adapter.persistence.Query;
import java.util.Map;
import org.junit.jupiter.api.Test;

class UserQueryTest {
    @Test
    void aUserIsFoundByEmailWithTheFoldingOfTheUniqueIndex() {
        assertThat(new FindUserByEmailQuery("a@b.c").build()).isEqualTo(new Query(
                "SELECT id, email, password_hash, password_version FROM users\n"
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

    @Test
    void aNewPasswordRaisesTheVersion() {
        assertThat(new SetPasswordQuery(7, "hash").build()).isEqualTo(new Query(
                "UPDATE users SET password_hash = :passwordHash, password_version = password_version + 1"
                        + " WHERE id = :userId",
                Map.of("userId", 7L, "passwordHash", "hash")));
        assertThat(new FindPasswordVersionQuery(7).build()).isEqualTo(
                new Query("SELECT password_version FROM users WHERE id = :userId", Map.of("userId", 7L)));
    }

    @Test
    void anAccountIsDeletedByTheUsersIdAfterItIsLocked() {
        assertThat(new LockUserQuery(7).build())
                .isEqualTo(new Query("SELECT id FROM users WHERE id = :userId FOR UPDATE", Map.of("userId", 7L)));
        assertThat(new DeleteUserSessionsQuery(7).build()).isEqualTo(new Query(
                "DELETE FROM spring_session WHERE principal_name = :userId", Map.of("userId", "7")));
        assertThat(new DeleteUserQuery(7).build())
                .isEqualTo(new Query("DELETE FROM users WHERE id = :userId", Map.of("userId", 7L)));
    }
}
