package app.reminders.bdd;

import app.reminders.support.FakePushService;
import app.reminders.support.TestMail;
import app.reminders.support.TestPostgres;
import io.cucumber.java.Before;
import io.cucumber.spring.CucumberContextConfiguration;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@CucumberContextConfiguration
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(App.ClockConfig.class)
public class App {
    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfig {
        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }

        @Bean
        @Primary
        HttpClient fakePushClient() {
            return FakePushService.shared().client();
        }
    }

    static final TestMail MAIL = TestMail.start(Path.of("target", "bdd-mail-" + UUID.randomUUID()));

    @DynamicPropertySource
    static void mailGoesToTheCatcher(DynamicPropertyRegistry registry) {
        registry.add("reminders.mail.port", MAIL::port);
    }

    @DynamicPropertySource
    static void onlyTheFakeMayBeCalled(DynamicPropertyRegistry registry) {
        registry.add("reminders.push.allowed-hosts", FakePushService.shared()::host);
    }

    @Autowired
    JdbcClient db;

    @Autowired
    TestClock clock;

    @Before(order = 0)
    public void reset() {
        FakePushService.shared().reset();
        TestPostgres.emptyTables(db);
        clock.set(Instant.now());
    }
}
