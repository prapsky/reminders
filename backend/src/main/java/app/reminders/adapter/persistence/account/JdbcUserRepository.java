package app.reminders.adapter.persistence.account;

import app.reminders.adapter.persistence.Query;
import app.reminders.adapter.persistence.table.UserTable;
import app.reminders.application.account.UserRepository;
import java.util.Optional;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcUserRepository implements UserRepository {
    private static final RowMapper<User> TO_USER = (rs, row) -> new User(
            rs.getLong(UserTable.ID),
            rs.getString(UserTable.EMAIL),
            rs.getString(UserTable.PASSWORD_HASH),
            rs.getInt(UserTable.PASSWORD_VERSION));

    private final JdbcClient db;

    JdbcUserRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return prepare(new FindUserByEmailQuery(email).build()).query(TO_USER).optional();
    }

    @Override
    public Optional<String> findEmail(long id) {
        return prepare(new FindUserEmailQuery(id).build()).query(String.class).optional();
    }

    @Override
    public Optional<Integer> findPasswordVersion(long id) {
        return prepare(new FindPasswordVersionQuery(id).build()).query(Integer.class).optional();
    }

    @Override
    public boolean lock(long id) {
        return prepare(new LockUserQuery(id).build()).query(Long.class).optional().isPresent();
    }

    @Override
    public void setPassword(long id, String passwordHash) {
        prepare(new SetPasswordQuery(id, passwordHash).build()).update();
    }

    @Override
    public void delete(long id) {
        prepare(new DeleteUserQuery(id).build()).update();
    }

    @Override
    public Optional<Long> create(String email, String passwordHash) {
        return prepare(new InsertUserQuery(email, passwordHash).build()).query(Long.class).optional();
    }
}
