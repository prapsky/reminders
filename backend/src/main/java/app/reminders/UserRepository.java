package app.reminders;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class UserRepository {
    record User(long id, String email, String passwordHash) {}

    private final JdbcClient db;

    UserRepository(JdbcClient db) {
        this.db = db;
    }

    Optional<User> findByEmail(String email) {
        return db.sql("""
                SELECT id, email, password_hash FROM users
                WHERE lower(email COLLATE pg_c_utf8) = lower(CAST(:email AS text) COLLATE pg_c_utf8)
                """)
                .param("email", email)
                .query((rs, row) -> new User(rs.getLong("id"), rs.getString("email"), rs.getString("password_hash")))
                .optional();
    }

    Optional<String> findEmail(long id) {
        return db.sql("SELECT email FROM users WHERE id = :id").param("id", id).query(String.class).optional();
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
