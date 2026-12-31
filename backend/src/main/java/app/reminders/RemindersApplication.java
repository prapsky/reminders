package app.reminders;

import java.time.Clock;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

@SpringBootApplication
public class RemindersApplication {
    /** The one time source, so that tests can set the time. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Runs before the connection pool is built, whose own message does not say what to set. */
    @Bean
    static BeanFactoryPostProcessor requireDatabaseSettings(Environment environment) {
        return factory -> {
            String missing = Stream.of("url", "username", "password")
                    .filter(name -> !environment.containsProperty("spring.datasource." + name))
                    .map(name -> "SPRING_DATASOURCE_" + name.toUpperCase(Locale.ROOT))
                    .collect(Collectors.joining(", "));
            if (!missing.isEmpty()) {
                throw new IllegalStateException("Database settings are missing. Set the environment variables " + missing);
            }
        };
    }

    public static void main(String[] args) {
        SpringApplication.run(RemindersApplication.class, args);
    }
}
