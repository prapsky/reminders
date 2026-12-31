package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

class MailSettingsTest {
    private final Map<String, Object> variables = new HashMap<>(Map.of(
            "REMINDERS_MAIL_HOST", "smtp.example.com",
            "REMINDERS_MAIL_PORT", "587",
            "REMINDERS_MAIL_USERNAME", "account",
            "REMINDERS_MAIL_PASSWORD", " secret with spaces ",
            "REMINDERS_MAIL_ENCRYPTION", "STARTTLS",
            "REMINDERS_MAIL_FROM", "sender@example.com"));

    private MailSettings read() {
        var environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().replace(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource(
                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, variables));
        return MailSettings.from(environment);
    }

    @Test
    void comeFromTheEnvironment() {
        assertThat(read()).isEqualTo(new MailSettings("smtp.example.com", 587, "account", " secret with spaces ",
                MailSettings.Encryption.STARTTLS, "sender@example.com"));
        assertThat(read().toString()).isEqualTo("MailSettings");
    }

    @Test
    void sayWhatIsMissing() {
        variables.clear();

        assertThatThrownBy(this::read).hasMessage("Mail settings are missing. Set the environment variables "
                + "REMINDERS_MAIL_HOST, REMINDERS_MAIL_PORT, REMINDERS_MAIL_FROM, REMINDERS_MAIL_ENCRYPTION");
    }

    @ParameterizedTest
    @CsvSource({
        "PORT, 0, PORT",
        "PORT, 65536, PORT",
        "PORT, smtp, PORT",
        "ENCRYPTION, ssl, ENCRYPTION",
        "FROM, not-an-address, FROM",
        "FROM, 'a@example.com,b@example.com', FROM",
        "USERNAME, '', USERNAME",
        "PASSWORD, '', PASSWORD",
        "ENCRYPTION, none, ENCRYPTION" // a password would cross the network unencrypted
    })
    void refuseAValueThatCannotWork(String name, String value, String named) {
        variables.put("REMINDERS_MAIL_" + name, value);

        assertThatThrownBy(this::read)
                .hasMessageContaining("REMINDERS_MAIL_" + named)
                .hasMessageNotContaining("secret with spaces");
    }

    @Test
    void allowSigningInUnencryptedOnThisComputerOnly() {
        variables.put("REMINDERS_MAIL_ENCRYPTION", "none");
        variables.put("REMINDERS_MAIL_HOST", "localhost");

        assertThat(read().encryption()).isEqualTo(MailSettings.Encryption.NONE);
    }
}
