package app.reminders;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

@SpringBootApplication
public class RemindersApplication {
    /** The one time source, so that tests can set the time. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Reaches the push services. No redirects: an endpoint must not send the server elsewhere. */
    @Bean
    HttpClient pushHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** A number or a boolean where the contract says text is a 400, not text. */
    @Bean
    JsonMapperBuilderCustomizer noScalarsAsText() {
        return builder -> builder.withCoercionConfig(LogicalType.Textual, text -> text
                .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail));
    }

    /** Runs before the connection pool is built, whose message does not say what to set. Reads the push, mail and site ones too. */
    @Bean
    static BeanFactoryPostProcessor requireSettings(Environment environment) {
        return factory -> {
            String missing = Stream.of("url", "username", "password")
                    .filter(name -> !environment.containsProperty("spring.datasource." + name))
                    .map(name -> "SPRING_DATASOURCE_" + name.toUpperCase(Locale.ROOT))
                    .collect(Collectors.joining(", "));
            if (!missing.isEmpty()) {
                throw new IllegalStateException("Database settings are missing. Set the environment variables " + missing);
            }
            factory.registerSingleton("pushSettings", PushSettings.from(environment));
            factory.registerSingleton("mailSettings", MailSettings.from(environment));
            factory.registerSingleton("siteSettings", SiteSettings.from(environment));
        };
    }

    public static void main(String[] args) {
        SpringApplication.run(RemindersApplication.class, args);
    }
}
