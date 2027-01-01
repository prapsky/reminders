package app.reminders.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

class SiteSettingsTest {
    private static SiteSettings read(String value) {
        var environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().replace(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource(
                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        Map.of("REMINDERS_SITE_URL", value)));
        return SiteSettings.from(environment);
    }

    @ParameterizedTest
    @CsvSource({
        "https://reminders.example.com,      https://reminders.example.com",
        "' HTTPS://reminders.example.com/ ', https://reminders.example.com",
        "https://reminders.example.com:8443, https://reminders.example.com:8443",
        "http://localhost:8080,              http://localhost:8080",
        "http://127.0.0.1:8080,              http://127.0.0.1:8080",
        "http://[::1]:8080,                  http://[::1]:8080"
    })
    void anHttpsAddressOrThisComputerIsTakenWithoutTheClosingSlash(String value, String url) {
        assertThat(read(value).url()).isEqualTo(url);
    }

    @Test
    void sayWhatIsMissing() {
        assertThatThrownBy(() -> read("  "))
                .hasMessage("Site settings are missing. Set the environment variables REMINDERS_SITE_URL");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "reminders.example.com", "http://reminders.example.com", "http://localhost.example.com", "ftp://localhost",
        "https://", "https:reminders.example.com", "https://reminders.example.com/app",
        "https://reminders.example.com?a=b", "https://reminders.example.com#x", "https://secret@reminders.example.com",
        "https://reminders.example.com:0", "https://reminders.example.com:65536", "https://exa mple.com"
    })
    void refuseAValueThatCannotStartALink(String value) {
        assertThatThrownBy(() -> read(value))
                .hasMessage("REMINDERS_SITE_URL must be the site's address, such as https://reminders.example.com, "
                        + "without a path; http only for localhost");
    }
}
