package app.reminders.adapter.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.application.notification.Sender;
import app.reminders.support.FakePushService;
import app.reminders.support.SignedInClient;
import app.reminders.support.TestPostgres;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext // its sender must not run on into other tests
class SenderScheduleTest {
    private static final FakePushService PUSH = FakePushService.shared();

    @TestConfiguration(proxyBeanMethods = false)
    static class Fake {
        @Bean
        @Primary
        java.net.http.HttpClient fakePushClient() {
            return PUSH.client();
        }
    }

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        registry.add("reminders.sender.enabled", () -> "true");
        registry.add("reminders.push.allowed-hosts", PUSH::host);
    }

    @org.springframework.boot.test.web.server.LocalServerPort
    int port;

    @Autowired
    JdbcClient db;

    @Autowired
    Sender sender;

    @AfterAll
    static void release() {
        PUSH.reset();
    }

    @Test
    void aDueReminderReachesThePhoneWithinAMinute() throws Exception {
        synchronized (sender) { // emptying the tables under a running send would deadlock
            TestPostgres.emptyTables(db);
        }
        var ani = SignedInClient.signUp(port, "ani@example.com");
        var phone = PUSH.newPhone();
        assertThat(ani.put("/api/phone", phone.subscription()).statusCode()).isEqualTo(204);
        assertThat(ani.post("/api/reminders", """
                        {"title":"Dentist","description":null,"date":"2099-01-10","time":"09:00","timeZone":"Asia/Jakarta"}""")
                .statusCode()).isEqualTo(201);

        db.sql("UPDATE reminders SET due_at = now() + interval '2 seconds'").update();

        var until = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (phone.received().isEmpty() && System.nanoTime() < until) {
            Thread.sleep(100);
        }
        assertThat(phone.received()).singleElement()
                .satisfies(message -> assertThat(message.title()).isEqualTo("Dentist"));
    }
}
