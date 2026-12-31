package app.reminders;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Runs within the transaction of {@link PhoneService}. */
@Repository
class PhoneRepository {
    private final JdbcClient db;

    PhoneRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    /** Waits until no other transaction is writing a phone. */
    void lockWrites() {
        prepare(new LockPhoneWritesQuery().build()).query((rs, row) -> 0).single();
    }

    /** Empty = there is no such session (any more). */
    Optional<String> holdSession(String sessionId) {
        return prepare(new HoldSessionQuery(sessionId).build()).query(String.class).optional();
    }

    void delete(String session, String endpoint) {
        prepare(new DeleteReplacedPhonesQuery(session, endpoint).build()).update();
    }

    void insert(String session, PushSubscription phone) {
        prepare(new InsertPhoneQuery(session, phone).build()).update();
    }
}
