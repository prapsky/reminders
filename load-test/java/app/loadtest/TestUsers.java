package app.loadtest;

import app.reminders.FakePushService;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/** The load test's own rows. Its users are the ones with an address at {@link #DOMAIN}; it touches no others. */
final class TestUsers {
    private static final String DOMAIN = "@load.example.test";
    private static final String OWN = "email LIKE 'load-%" + DOMAIN + "'";

    /** Reads only. @throws IllegalStateException when the database holds a user the load test did not make */
    static void requireNoOthers(Connection db) throws SQLException {
        try (var statement = db.createStatement()) {
            var table = statement.executeQuery("SELECT to_regclass('users') IS NOT NULL");
            table.next();
            if (!table.getBoolean(1)) {
                return; // a new database
            }
            var others = statement.executeQuery("SELECT EXISTS (SELECT 1 FROM users WHERE NOT (" + OWN + "))");
            others.next();
            if (others.getBoolean(1)) {
                throw new IllegalStateException(
                        "Refused: the database holds users the load test did not make. Give it an empty database.");
            }
        }
    }

    /**
     * Replaces the load test's rows with {@code count} users, each with a session, a phone of the fake service and a
     * reminder due at {@code due}, in one transaction: the application sees all of them or none.
     */
    static List<FakePushService.Phone> fill(Connection db, FakePushService push, int count, Instant due)
            throws SQLException {
        requireNoOthers(db);
        var phones = new ArrayList<FakePushService.Phone>(count);
        db.setAutoCommit(false);
        try (var statement = db.createStatement()) {
            // a session is not tied to its user by a foreign key; phones, reminders and deliveries go along
            statement.execute("DELETE FROM spring_session WHERE principal_name IN (SELECT id::text FROM users WHERE "
                    + OWN + ")");
            statement.execute("DELETE FROM users WHERE " + OWN);
            try (var users = db.prepareStatement("INSERT INTO users (email, password_hash) "
                    // not a hash of anything: nobody can sign in as one of these users
                    + "SELECT 'load-' || n || ?, 'no-password' FROM generate_series(1, ?) n")) {
                users.setString(1, DOMAIN);
                users.setInt(2, count);
                users.executeUpdate();
            }
            long now = System.currentTimeMillis();
            long life = Duration.ofDays(1).toMillis();
            statement.execute("""
                    INSERT INTO spring_session (primary_id, session_id, creation_time, last_access_time,
                        max_inactive_interval, expiry_time, principal_name)
                    SELECT gen_random_uuid()::text, gen_random_uuid()::text, %d, %d, %d, %d, id::text
                    FROM users WHERE %s""".formatted(now, now, life / 1000, now + life, OWN));
            var sessions = statement.executeQuery("SELECT s.primary_id FROM spring_session s "
                    + "JOIN users u ON u.id::text = s.principal_name WHERE u." + OWN);
            try (var insert = db.prepareStatement(
                    "INSERT INTO phones (session_primary_id, endpoint, p256dh, auth) VALUES (?, ?, ?, ?)")) {
                while (sessions.next()) {
                    var phone = push.newPhone();
                    phones.add(phone);
                    insert.setString(1, sessions.getString(1));
                    insert.setString(2, phone.endpoint);
                    insert.setString(3, phone.p256dh);
                    insert.setString(4, phone.auth);
                    insert.addBatch();
                }
                insert.executeBatch();
            }
            try (var reminders = db.prepareStatement(
                    "INSERT INTO reminders (user_id, title, due_at) SELECT id, 'Load test', ? FROM users WHERE " + OWN)) {
                reminders.setObject(1, due.atOffset(ZoneOffset.UTC));
                reminders.executeUpdate();
            }
            db.commit();
        } catch (SQLException e) {
            db.rollback();
            throw e;
        } finally {
            db.setAutoCommit(true);
        }
        return phones;
    }
}
