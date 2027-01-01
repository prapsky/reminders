package app.reminders.adapter.web.security;

import static java.nio.charset.StandardCharsets.ISO_8859_1;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.support.SignedInClient;
import app.reminders.support.TestPostgres;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;

/** A session stores {@link CurrentUser} under its full class name, which moving the class changed. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OldSessionTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    /** A class name as Java serialization writes it: two bytes of length, then the name. */
    private static String written(String name) {
        return "" + (char) 0 + (char) name.length() + name;
    }

    private void renameTheClassInTheStoredSession() {
        String select = "SELECT attribute_bytes FROM spring_session_attributes WHERE attribute_name = 'SPRING_SECURITY_CONTEXT'";
        String now = new String(db.sql(select).query(byte[].class).single(), ISO_8859_1);
        String before = now.replace(written(CurrentUser.class.getName()), written("app.reminders.CurrentUser"));
        assertThat(before).isNotEqualTo(now);
        db.sql("UPDATE spring_session_attributes SET attribute_bytes = :bytes WHERE attribute_name = 'SPRING_SECURITY_CONTEXT'")
                .param("bytes", before.getBytes(ISO_8859_1))
                .update();
    }

    @Test
    void aSessionFromBeforeTheMoveIsSignedOutByTheMigration() throws Exception {
        TestPostgres.emptyTables(db);
        var client = SignedInClient.signUp(port, "dewi@example.com");
        renameTheClassInTheStoredSession();

        // ran at start already, on no sessions: run it again on this one
        db.sql(new ClassPathResource("db/migration/V10__end_sessions_after_class_move.sql").getContentAsString(UTF_8))
                .update();

        assertThat(client.get("/api/account").statusCode()).isEqualTo(401);
        assertThat(db.sql("SELECT count(*) FROM users").query(Long.class).single()).isEqualTo(1);
    }
}
