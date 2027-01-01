package app.reminders;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ReminderRepository {
    private static final RowMapper<Reminder> TO_REMINDER = (rs, row) -> new Reminder(
            rs.getLong(ReminderTable.ID),
            rs.getString(ReminderTable.TITLE),
            rs.getString(ReminderTable.DESCRIPTION),
            rs.getObject(ReminderTable.DUE_AT, OffsetDateTime.class).toInstant());

    private final JdbcClient db;

    ReminderRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    /** Empty = there is no such user (any more). */
    Optional<Reminder> create(long userId, ReminderInput input, UUID requestId) {
        return prepare(new InsertReminderQuery(userId, input, requestId).build()).query(TO_REMINDER).optional();
    }

    /** Locks until the transaction ends. */
    void lockAll(long userId) {
        prepare(new LockRemindersQuery(userId).build()).query(Long.class).list();
    }

    long count(long userId) {
        return prepare(new ListRemindersQuery(userId).buildCount()).query(Long.class).single();
    }

    List<Reminder> list(long userId, Paging paging) {
        return prepare(new ListRemindersQuery(userId).build(paging)).query(TO_REMINDER).list();
    }

    Optional<Reminder> find(long userId, long id) {
        return prepare(new FindReminderQuery(userId, id).build()).query(TO_REMINDER).optional();
    }

    /** Empty = this user has no such reminder. */
    Optional<Reminder> update(long userId, long id, ReminderInput input) {
        return prepare(new UpdateReminderQuery(userId, id, input).build()).query(TO_REMINDER).optional();
    }

    /** false = this user has no such reminder. */
    boolean delete(long userId, long id) {
        return prepare(new DeleteReminderQuery(userId, id).build()).update() > 0;
    }
}
