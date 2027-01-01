package app.reminders;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The notifications still to send. Every method is one statement, so none holds a lock after it returns. */
@Repository
class DeliveryRepository {
    private static final RowMapper<Delivery> TO_DELIVERY = (rs, rowNum) -> {
        String endpoint = rs.getString(PhoneTable.ENDPOINT);
        return new Delivery(
                rs.getLong(DeliveryTable.REMINDER),
                rs.getObject(DeliveryTable.DUE_AT, OffsetDateTime.class).toInstant(),
                rs.getString(DeliveryTable.SESSION),
                rs.getString(DeliveryTable.HOST),
                rs.getInt(DeliveryTable.ATTEMPTS),
                rs.getString(ReminderTable.TITLE),
                rs.getString(ReminderTable.DESCRIPTION),
                endpoint == null
                        ? null
                        : new PushSubscription(endpoint, rs.getString(PhoneTable.P256DH), rs.getString(PhoneTable.AUTH)));
    };

    private final JdbcClient db;

    DeliveryRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    /** Writes the deliveries of up to {@code limit} reminders that have come due; returns how many it took. */
    int queueDue(Instant now, int limit) {
        return prepare(new QueueDueQuery(now, limit).build()).query(Integer.class).single();
    }

    List<Delivery> claim(Instant now, Instant until, int limit, List<String> busyHosts) {
        return prepare(new ClaimDeliveriesQuery(now, until, limit, busyHosts).build()).query(TO_DELIVERY).list();
    }

    void delete(Delivery delivery) {
        prepare(new DeleteDeliveryQuery(delivery).build()).update();
    }

    void retry(Delivery delivery, Instant at) {
        prepare(new RetryDeliveryQuery(delivery, at).build()).update();
    }
}
