package app.reminders.bdd;

import app.reminders.TestPostgres;
import io.cucumber.java.Before;
import io.cucumber.spring.CucumberContextConfiguration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The real application, started once on a random port; every scenario begins with empty tables. */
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
    }

    @Autowired
    JdbcClient db;

    @Autowired
    TestClock clock;

    @Before(order = 0)
    public void reset() {
        TestPostgres.emptyTables(db);
        clock.set(Instant.now()); // nothing is left over from the scenario before
    }
}
