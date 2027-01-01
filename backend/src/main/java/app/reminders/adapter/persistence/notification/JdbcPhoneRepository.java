package app.reminders.adapter.persistence.notification;

import app.reminders.adapter.persistence.Query;
import app.reminders.application.notification.PhoneRepository;
import app.reminders.application.notification.PhoneService;
import app.reminders.domain.notification.PushSubscription;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Writing a phone runs within the transaction of {@link PhoneService}. */
@Repository
class JdbcPhoneRepository implements PhoneRepository {
    private final JdbcClient db;

    JdbcPhoneRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    @Override
    public void lockWrites() {
        prepare(new LockPhoneWritesQuery().build()).query((rs, row) -> 0).single();
    }

    @Override
    public void delete(String session, String endpoint) {
        prepare(new DeleteReplacedPhonesQuery(session, endpoint).build()).update();
    }

    @Override
    public boolean deleteGone(String session, String endpoint) {
        return prepare(new DeleteGonePhoneQuery(session, endpoint).build()).update() > 0;
    }

    @Override
    public void insert(String session, PushSubscription phone) {
        prepare(new InsertPhoneQuery(session, phone).build()).update();
    }
}
