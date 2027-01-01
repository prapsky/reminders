package app.reminders;

import java.util.Optional;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class UserRepository {
    record User(long id, String email, String passwordHash, int passwordVersion) {}

    private static final RowMapper<User> TO_USER = (rs, row) -> new User(
            rs.getLong(UserTable.ID),
            rs.getString(UserTable.EMAIL),
            rs.getString(UserTable.PASSWORD_HASH),
            rs.getInt(UserTable.PASSWORD_VERSION));

    private final JdbcClient db;

    UserRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    Optional<User> findByEmail(String email) {
        return prepare(new FindUserByEmailQuery(email).build()).query(TO_USER).optional();
    }

    Optional<String> findEmail(long id) {
        return prepare(new FindUserEmailQuery(id).build()).query(String.class).optional();
    }

    /** Empty = there is no such user. */
    Optional<Integer> findPasswordVersion(long id) {
        return prepare(new FindPasswordVersionQuery(id).build()).query(Integer.class).optional();
    }

    /** Until the transaction ends, nothing can be added for this user. False = there is no such user. */
    boolean lock(long id) {
        return prepare(new LockUserQuery(id).build()).query(Long.class).optional().isPresent();
    }

    void deleteSessions(long id) {
        prepare(new DeleteUserSessionsQuery(id).build()).update();
    }

    void setPassword(long id, String passwordHash) {
        prepare(new SetPasswordQuery(id, passwordHash).build()).update();
    }

    void delete(long id) {
        prepare(new DeleteUserQuery(id).build()).update();
    }

    /** The new user's id; empty = the email already has an account. */
    Optional<Long> create(String email, String passwordHash) {
        return prepare(new InsertUserQuery(email, passwordHash).build()).query(Long.class).optional();
    }
}
