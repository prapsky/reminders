package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.ConnectException;
import java.net.Socket;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StartTest {
    @LocalServerPort
    int port;

    @Test
    void listensOnlyOnTheLoopbackAddress() throws Exception {
        new Socket("127.0.0.1", port).close();
        // a server on all addresses would answer on the IPv6 loopback too
        assertThatThrownBy(() -> new Socket("::1", port)).isInstanceOf(ConnectException.class);
    }

    @Test
    void doesNotStartWithoutDatabaseSettings() {
        assertThatThrownBy(() -> start(bareEnvironment()))
                .hasMessage("Database settings are missing. Set the environment variables "
                        + "SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME, SPRING_DATASOURCE_PASSWORD");
    }

    @Test
    void doesNotStartWithoutAPushKeyPair() {
        var environment = bareEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("database", Map.of(
                "spring.datasource.url", "jdbc:postgresql://localhost:1/none",
                "spring.datasource.username", "none",
                "spring.datasource.password", "")));

        assertThatThrownBy(() -> start(environment))
                .hasMessage("Push settings are missing. Set the environment variables "
                        + "REMINDERS_PUSH_PUBLIC_KEY, REMINDERS_PUSH_PRIVATE_KEY, REMINDERS_PUSH_SUBJECT");
    }

    @Test
    void doesNotStartWithoutMailSettings() {
        var keys = TestPushKeys.generate();
        var environment = bareEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("others", Map.of(
                "spring.datasource.url", "jdbc:postgresql://localhost:1/none",
                "spring.datasource.username", "none",
                "spring.datasource.password", "",
                "reminders.push.public-key", keys.publicKey(),
                "reminders.push.private-key", keys.privateKey(),
                "reminders.push.subject", "mailto:reminders@example.com")));

        assertThatThrownBy(() -> start(environment))
                .hasMessage("Mail settings are missing. Set the environment variables "
                        + "REMINDERS_MAIL_HOST, REMINDERS_MAIL_PORT, REMINDERS_MAIL_FROM");
    }

    @Test
    void doesNotStartWithoutTheSitesAddress() {
        var keys = TestPushKeys.generate();
        var environment = bareEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("others", Map.of(
                "spring.datasource.url", "jdbc:postgresql://localhost:1/none",
                "spring.datasource.username", "none",
                "spring.datasource.password", "",
                "reminders.push.public-key", keys.publicKey(),
                "reminders.push.private-key", keys.privateKey(),
                "reminders.push.subject", "mailto:reminders@example.com",
                "reminders.mail.host", "localhost",
                "reminders.mail.port", "1",
                "reminders.mail.from", "reminders@example.com")));

        assertThatThrownBy(() -> start(environment))
                .hasMessage("Site settings are missing. Set the environment variables REMINDERS_SITE_URL");
    }

    /** Without what the test run has set, and without the shell's variables. */
    private static StandardEnvironment bareEnvironment() {
        var environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        return environment;
    }

    private static void start(StandardEnvironment environment) {
        var application = new SpringApplication(RemindersApplication.class);
        application.setEnvironment(environment);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run().close();
    }
}
