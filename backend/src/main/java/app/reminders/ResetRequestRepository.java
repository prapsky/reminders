package app.reminders;

import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The requests for a reset link of the last hour, per network address. */
@Repository
class ResetRequestRepository {
    private final JdbcClient db;

    ResetRequestRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    /** Until the transaction ends, no other one counts a request of this address. */
    void lock(String address) {
        prepare(new LockResetAddressQuery(address).build()).query((rs, row) -> 0).list();
    }

    /** False = the address is at the limit, and the request is not counted. */
    boolean count(String address, Instant now, Instant expiresAt, int limit) {
        return prepare(new InsertResetRequestQuery(address, now, expiresAt, limit).build()).update() > 0;
    }

    void deleteExpired(Instant now) {
        prepare(new DeleteExpiredResetRequestsQuery(now).build()).update();
    }
}
