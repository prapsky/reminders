package app.reminders;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ReminderRepository {
    private static final RowMapper<Reminder> TO_REMINDER = (rs, row) -> new Reminder(
            rs.getLong(ReminderQueries.ID),
            rs.getString(ReminderQueries.TITLE),
            rs.getString(ReminderQueries.DESCRIPTION),
            rs.getObject(ReminderQueries.DUE_AT, OffsetDateTime.class).toInstant());

    private final JdbcClient db;

    ReminderRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(ReminderQueries.Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    Reminder create(long userId, ReminderInput input) {
        return prepare(ReminderQueries.insert(userId, input)).query(TO_REMINDER).single();
    }

    long count(long userId) {
        return prepare(ReminderQueries.count(userId)).query(Long.class).single();
    }

    List<Reminder> list(long userId, Paging paging) {
        return prepare(ReminderQueries.list(userId, paging)).query(TO_REMINDER).list();
    }

    Optional<Reminder> find(long userId, long id) {
        return prepare(ReminderQueries.find(userId, id)).query(TO_REMINDER).optional();
    }

    /** Empty = this user has no such reminder. */
    Optional<Reminder> update(long userId, long id, ReminderInput input) {
        return prepare(ReminderQueries.update(userId, id, input)).query(TO_REMINDER).optional();
    }

    /** false = this user has no such reminder. */
    boolean delete(long userId, long id) {
        return prepare(ReminderQueries.delete(userId, id)).update() > 0;
    }
}
