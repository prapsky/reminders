package app.reminders.adapter.persistence.reminder;

import app.reminders.adapter.persistence.Query;
import app.reminders.adapter.persistence.table.ReminderTable;
import app.reminders.application.reminder.Paging;
import app.reminders.application.reminder.ReminderRepository;
import app.reminders.domain.reminder.Reminder;
import app.reminders.domain.reminder.ReminderInput;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcReminderRepository implements ReminderRepository {
    private static final RowMapper<Reminder> TO_REMINDER = (rs, row) -> new Reminder(
            rs.getLong(ReminderTable.ID),
            rs.getString(ReminderTable.TITLE),
            rs.getString(ReminderTable.DESCRIPTION),
            rs.getObject(ReminderTable.DUE_AT, OffsetDateTime.class).toInstant());

    private final JdbcClient db;

    JdbcReminderRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    @Override
    public Optional<Reminder> create(long userId, ReminderInput input, UUID requestId) {
        return prepare(new InsertReminderQuery(userId, input, requestId).build()).query(TO_REMINDER).optional();
    }

    @Override
    public void lockAll(long userId) {
        prepare(new LockRemindersQuery(userId).build()).query(Long.class).list();
    }

    long count(long userId) {
        return prepare(new ListRemindersQuery(userId).buildCount()).query(Long.class).single();
    }

    List<Reminder> list(long userId, Paging paging) {
        return prepare(new ListRemindersQuery(userId).build(paging)).query(TO_REMINDER).list();
    }

    @Override
    public Optional<Reminder> find(long userId, long id) {
        return prepare(new FindReminderQuery(userId, id).build()).query(TO_REMINDER).optional();
    }

    @Override
    public Optional<Reminder> update(long userId, long id, ReminderInput input) {
        return prepare(new UpdateReminderQuery(userId, id, input).build()).query(TO_REMINDER).optional();
    }

    @Override
    public boolean delete(long userId, long id) {
        return prepare(new DeleteReminderQuery(userId, id).build()).update() > 0;
    }
}
