package app.reminders.adapter.persistence.account;

import app.reminders.adapter.persistence.Query;
import app.reminders.application.account.ResetRequestRepository;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcResetRequestRepository implements ResetRequestRepository {
    private final JdbcClient db;

    JdbcResetRequestRepository(JdbcClient db) {
        this.db = db;
    }

    private JdbcClient.StatementSpec prepare(Query query) {
        return db.sql(query.sql()).params(query.params());
    }

    @Override
    public void lock(String address) {
        prepare(new LockResetAddressQuery(address).build()).query((rs, row) -> 0).list();
    }

    @Override
    public boolean count(String address, Instant now, Instant expiresAt, int limit) {
        return prepare(new InsertResetRequestQuery(address, now, expiresAt, limit).build()).update() > 0;
    }

    @Override
    public void deleteExpired(Instant now) {
        prepare(new DeleteExpiredResetRequestsQuery(now).build()).update();
    }
}
