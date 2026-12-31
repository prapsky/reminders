package app.reminders;

import static app.reminders.TestPushKeys.text;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

/** A phone's endpoint and keys are secrets: they reach neither a log nor an error reply. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class PhoneLogTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    @Autowired
    PushSettings settings;

    @Test
    void refusedAndFailedRequestsRepeatNoSecret(CapturedOutput output) throws Exception {
        TestPostgres.emptyTables(db);
        var ani = SignedInClient.signUp(port, "ani@example.com");
        String p256dh = TestPushKeys.generate().publicKey();
        String auth = text("sixteen-byte-key".getBytes());
        String endpoint = "https://fcm.googleapis.com/fcm/send/SECRETPATH";
        String keys = "{\"p256dh\":\"" + p256dh + "\",\"auth\":\"" + auth + "\"}";
        String valid = "{\"endpoint\":\"" + endpoint + "\",\"keys\":" + keys + "}";

        var replies = new ArrayList<String>();
        for (String body : new String[] {
            "{\"endpoint\":\"https://example.com/SECRETPATH\",\"keys\":" + keys + "}",
            "{\"endpoint\":\"" + endpoint + "\",\"keys\":\"" + auth + "\"}", // wrong type: the parser quotes it
            "{\"endpoint\":\"" + endpoint + "\",\"keys\":{\"auth\":\"" + auth, // cut off
        }) {
            var response = ani.put("/api/phone", body);
            assertThat(response.statusCode()).isEqualTo(400);
            replies.add(response.body());
        }
        // the real database refuses the row, so the real server fails
        db.sql("ALTER TABLE phones ADD CONSTRAINT qa_cannot_save CHECK (false) NOT VALID").update();
        try {
            var response = ani.put("/api/phone", valid);
            assertThat(response.statusCode()).isEqualTo(500);
            assertThat(response.body()).isEqualTo("{\"error\":\"server_error\",\"fields\":{}}");
            replies.add(response.body());
        } finally {
            db.sql("ALTER TABLE phones DROP CONSTRAINT qa_cannot_save").update();
        }

        assertThat(output.getAll()).contains("qa_cannot_save"); // the log was captured
        assertThat(output.getAll() + replies)
                .doesNotContain("SECRETPATH", auth, p256dh, settings.privateKey());
    }
}
