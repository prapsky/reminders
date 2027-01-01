package app.reminders.adapter.persistence.notification;

import app.reminders.adapter.persistence.Query;
import app.reminders.adapter.persistence.table.DeliveryTable;
import app.reminders.adapter.persistence.table.PhoneTable;
import app.reminders.adapter.persistence.table.ReminderTable;
import app.reminders.application.notification.DeliveryRepository;
import app.reminders.domain.notification.Delivery;
import app.reminders.domain.notification.Notification;
import app.reminders.domain.notification.PushSubscription;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcDeliveryRepository implements DeliveryRepository {
    private static final RowMapper<Delivery> TO_DELIVERY = (rs, rowNum) -> new Delivery(
            rs.getLong(DeliveryTable.REMINDER),
            rs.getObject(DeliveryTable.DUE_AT, OffsetDateTime.class).toInstant(),
            rs.getString(DeliveryTable.SESSION),
            rs.getString(DeliveryTable.HOST),
            rs.getInt(DeliveryTable.ATTEMPTS));
    private static final RowMapper<Notification> TO_NOTIFICATION = (rs, rowNum) -> new Notification(
            rs.getString(ReminderTable.TITLE),
            rs.getString(ReminderTable.DESCRIPTION),
            new PushSubscription(rs.getString(PhoneTable.ENDPOINT), rs.getString(PhoneTable.P256DH),
                    rs.getString(PhoneTable.AUTH)));

    private final JdbcClient db;

    JdbcDeliveryRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    @Override
    public int queueDue(Instant now, int limit) {
        return prepare(new QueueDueQuery(now, limit).build()).query(Integer.class).single();
    }

    @Override
    public List<Delivery> claim(Instant now, Instant until, int limit, List<String> busyHosts) {
        return prepare(new ClaimDeliveriesQuery(now, until, limit, busyHosts).build()).query(TO_DELIVERY).list();
    }

    @Override
    public Optional<Notification> find(Delivery delivery, Instant now) {
        return prepare(new FindNotificationQuery(delivery, now).build()).query(TO_NOTIFICATION).optional();
    }

    @Override
    public void delete(Delivery delivery) {
        prepare(new DeleteDeliveryQuery(delivery).build()).update();
    }

    @Override
    public void retry(Delivery delivery, Instant at) {
        prepare(new RetryDeliveryQuery(delivery, at).build()).update();
    }
}
