package app.loadtest;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class LocalDatabaseTest {
    @ParameterizedTest
    @ValueSource(strings = {
        "jdbc:postgresql://localhost/reminders",
        "jdbc:postgresql://localhost:5433/reminders",
        "jdbc:postgresql://127.0.0.1:5432/load_test",
        "jdbc:postgresql://[::1]:5432/load-test"})
    void takesADatabaseOnThisComputer(String url) {
        assertDoesNotThrow(() -> LocalDatabase.require(url));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "jdbc:postgresql://db.example.test/reminders",
        "jdbc:postgresql://192.0.2.10:5432/reminders",
        "jdbc:postgresql://[2001:db8::1]:5432/reminders",
        "jdbc:postgresql://localhost.example.test/reminders",
        "jdbc:postgresql://0.0.0.0/reminders",
        "jdbc:postgresql://localhost,db.example.test/reminders",
        "jdbc:postgresql://localhost:5432,db.example.test:5432/reminders",
        "jdbc:postgresql:reminders",
        "jdbc:postgresql:///reminders",
        "jdbc:postgresql://:5432/reminders",
        "jdbc:postgresql://localhost/reminders?PGHOST=db.example.test",
        "jdbc:postgresql://localhost/reminders?service=other",
        "jdbc:postgresql://localhost/reminders?socketFactory=x",
        "jdbc:postgresql://user@db.example.test/reminders",
        "jdbc:postgresql://localhost@db.example.test/reminders",
        "jdbc:postgresql://localhost%2Cdb.example.test/reminders",
        "jdbc:postgresql://::1:5432/reminders",
        "jdbc:postgresql://localhost",
        "jdbc:mysql://localhost/reminders",
        "postgresql://localhost/reminders"})
    void refusesEverythingElse(String url) {
        assertThrows(IllegalArgumentException.class, () -> LocalDatabase.require(url));
    }
}
