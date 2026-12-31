package app.reminders;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class UserRepository {
    private final JdbcClient db;

    UserRepository(JdbcClient db) {
        this.db = db;
    }

    /** The new user's id; empty = the email already has an account. The unique index decides, also in a race. */
    Optional<Long> create(String email, String passwordHash) {
        return db.sql("""
                INSERT INTO users (email, password_hash) VALUES (:email, :passwordHash)
                ON CONFLICT DO NOTHING RETURNING id
                """)
                .param("email", email)
                .param("passwordHash", passwordHash)
                .query(Long.class)
                .optional();
    }
}
