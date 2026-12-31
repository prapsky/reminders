package app.reminders;

import static app.reminders.TestPushKeys.text;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.test.context.bean.override.convention.TestBean;

/** GET /api/push-key and PUT /api/phone, with real sessions on real PostgreSQL. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PhoneTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    @Autowired
    JdbcIndexedSessionRepository sessions;

    @Autowired
    PushSettings settings;

    @TestBean
    PasswordEncoder passwords; // many accounts; PasswordCostTest proves the real cost

    static PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(4);
    }

    private static final String P256DH = TestPushKeys.generate().publicKey();
    private static final String AUTH = text(new byte[16]);
    private static final String FIRST = "https://fcm.googleapis.com/fcm/send/first";
    private static final String SECOND = "https://web.push.apple.com/second";

    @BeforeEach
    void emptyTables() {
        TestPostgres.emptyTables(db);
    }

    /** As PushSubscription.toJSON() writes it. */
    private static String phone(String endpoint) {
        return "{\"endpoint\":\"" + endpoint + "\",\"expirationTime\":null,\"keys\":{\"p256dh\":\"" + P256DH
                + "\",\"auth\":\"" + AUTH + "\"}}";
    }

    /** The user and the endpoint of every stored phone. */
    private List<String> phones() {
        return db.sql("""
                        SELECT u.email || ' ' || p.endpoint FROM phones p
                        JOIN spring_session s ON s.primary_id = p.session_primary_id
                        JOIN users u ON u.id::text = s.principal_name
                        ORDER BY 1""")
                .query(String.class)
                .list();
    }

    private SignedInClient signUp(String name) throws Exception {
        return SignedInClient.signUp(port, name + "@example.com");
    }

    private void save(SignedInClient client, String endpoint) throws Exception {
        var response = client.put("/api/phone", phone(endpoint));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(204);
    }

    @Test
    void thePhoneOfTheSignedInUserIsRememberedAsSent() throws Exception {
        var response = signUp("ani").put("/api/phone", phone(FIRST));

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.body()).isEmpty();
        assertThat(phones()).containsExactly("ani@example.com " + FIRST);
        assertThat(db.sql("SELECT p256dh || ' ' || auth FROM phones").query(String.class).single())
                .isEqualTo(P256DH + " " + AUTH);
    }

    @Test
    void aUserCanHaveSeveralPhonesAndARenewedSubscriptionReplacesTheOld() throws Exception {
        var ani = signUp("ani");
        var other = signUp("budi");
        save(ani, FIRST);
        save(other, SECOND);

        save(ani, FIRST + "-renewed");
        save(ani, FIRST + "-renewed");

        assertThat(phones()).containsExactly(
                "ani@example.com " + FIRST + "-renewed", "budi@example.com " + SECOND);
    }

    @Test
    void aPhoneMovesToTheUserWhoSignedInLast() throws Exception {
        save(signUp("ani"), FIRST);

        save(signUp("budi"), FIRST); // the first session has not ended

        assertThat(phones()).containsExactly("budi@example.com " + FIRST);
    }

    @Test
    void signingOutRemovesThePhoneOfThatSessionOnly() throws Exception {
        var ani = signUp("ani");
        save(ani, FIRST);
        save(signUp("budi"), SECOND);

        assertThat(ani.delete("/api/session").statusCode()).isEqualTo(204);

        assertThat(phones()).containsExactly("budi@example.com " + SECOND);
        assertThat(db.sql("SELECT count(*) FROM phones").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void signingInAsSomeoneElseInTheSameBrowserRemovesThePhone() throws Exception {
        var ani = signUp("ani");
        signUp("budi");
        save(ani, FIRST);

        ani.post("/api/session", "{\"email\":\"budi@example.com\",\"password\":\"abcd1234\"}");

        assertThat(db.sql("SELECT count(*) FROM phones").query(Long.class).single()).isZero();
    }

    @Test
    void anExpiredSessionTakesItsPhoneWithIt() throws Exception {
        save(signUp("ani"), FIRST);
        db.sql("UPDATE spring_session SET expiry_time = 0").update();

        sessions.cleanUpExpiredSessions(); // runs every minute by itself

        assertThat(db.sql("SELECT count(*) FROM phones").query(Long.class).single()).isZero();
    }

    @Test
    void anEndpointOutsideTheAllowedHostsIsRefused() throws Exception {
        var response = signUp("ani").put("/api/phone", phone("https://evilpush.apple.com/x"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_input\",\"fields\":{\"endpoint\":\"not_valid\"}}");
        assertThat(phones()).isEmpty();
    }

    @Test
    void thePushKeyIsThePublicHalfAndNeedsASession() throws Exception {
        var response = signUp("ani").get("/api/push-key");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"publicKey\":\"" + settings.publicKey() + "\"}");
        var signedOut = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/push-key")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(signedOut.statusCode()).isEqualTo(401);
        assertThat(signedOut.body()).isEqualTo("{\"error\":\"signed_out\",\"fields\":{}}");
    }

    /** Starts them all at the same moment. */
    private static List<Integer> atOnce(List<Callable<HttpResponse<String>>> requests) throws Exception {
        var go = new CountDownLatch(1);
        try (var threads = Executors.newFixedThreadPool(requests.size())) {
            var running = new ArrayList<Future<HttpResponse<String>>>();
            for (var request : requests) {
                running.add(threads.submit(() -> {
                    go.await();
                    return request.call();
                }));
            }
            go.countDown();
            var statuses = new ArrayList<Integer>();
            for (var response : running) {
                statuses.add(response.get().statusCode());
            }
            return statuses;
        }
    }

    @Test
    void oneEndpointFromManySessionsAtOnceEndsInOnePhone() throws Exception {
        var clients = new ArrayList<SignedInClient>();
        for (int i = 0; i < 8; i++) {
            clients.add(signUp("user" + i));
        }
        for (int round = 0; round < 5; round++) {
            String endpoint = FIRST + round;
            var requests = clients.stream()
                    .<Callable<HttpResponse<String>>>map(c -> () -> c.put("/api/phone", phone(endpoint)))
                    .toList();

            assertThat(atOnce(requests)).containsOnly(204);
            assertThat(db.sql("SELECT endpoint FROM phones").query(String.class).list()).containsExactly(endpoint);
        }
    }

    @Test
    void manyEndpointsFromOneSessionAtOnceEndInOnePhone() throws Exception {
        var ani = signUp("ani");
        for (int round = 0; round < 5; round++) {
            var requests = new ArrayList<Callable<HttpResponse<String>>>();
            for (int i = 0; i < 8; i++) {
                String endpoint = FIRST + i;
                requests.add(() -> ani.put("/api/phone", phone(endpoint)));
            }

            assertThat(atOnce(requests)).containsOnly(204);
            assertThat(phones()).hasSize(1);
        }
    }

    @Test
    void savingWhileSigningOutLeavesNoPhoneAndNoServerError() throws Exception {
        for (int round = 0; round < 15; round++) {
            var ani = signUp("ani" + round);
            var budi = signUp("budi" + round);
            save(ani, FIRST);

            // the other user takes the endpoint over while its old owner signs out
            var statuses = atOnce(List.of(
                    () -> ani.delete("/api/session"),
                    () -> ani.put("/api/phone", phone(SECOND)),
                    () -> budi.put("/api/phone", phone(FIRST))));

            assertThat(statuses.get(0)).isEqualTo(204);
            assertThat(statuses.get(1)).isIn(204, 401);
            assertThat(statuses.get(2)).isEqualTo(204);
            assertThat(phones()).containsExactly("budi" + round + "@example.com " + FIRST);
        }
    }
}
