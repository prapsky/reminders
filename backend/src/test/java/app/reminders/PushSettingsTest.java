package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

class PushSettingsTest {
    private static final TestPushKeys KEYS = TestPushKeys.generate();

    private static MockEnvironment environment(String publicKey, String privateKey, String hosts) {
        return new MockEnvironment()
                .withProperty("reminders.push.public-key", publicKey)
                .withProperty("reminders.push.private-key", privateKey)
                .withProperty("reminders.push.allowed-hosts", hosts)
                .withProperty("reminders.push.subject", "mailto:reminders@example.com");
    }

    @Test
    void aPairThatBelongsTogetherIsAccepted() {
        for (int i = 0; i < 50; i++) { // some numbers have a leading zero byte
            var keys = TestPushKeys.generate();

            var settings = PushSettings.from(
                    environment(keys.publicKey(), keys.privateKey(), "fcm.googleapis.com, *.push.apple.com"));

            assertThat(settings.publicKey()).isEqualTo(keys.publicKey());
            assertThat(settings.allowedHosts()).isEqualTo(List.of("fcm.googleapis.com", "*.push.apple.com"));
        }
    }

    @Test
    void missingKeysAreNamed() {
        assertThatThrownBy(() -> PushSettings.from(environment("", " ", "fcm.googleapis.com")))
                .hasMessage("Push settings are missing. Set the environment variables "
                        + "REMINDERS_PUSH_PUBLIC_KEY, REMINDERS_PUSH_PRIVATE_KEY");
        assertThatThrownBy(() -> PushSettings.from(environment(KEYS.publicKey(), KEYS.privateKey(), "a.com")
                        .withProperty("reminders.push.subject", " ")))
                .hasMessage("Push settings are missing. Set the environment variables REMINDERS_PUSH_SUBJECT");
    }

    @Test
    void theTwoHalvesMustBelongTogether() {
        var other = TestPushKeys.generate();

        assertThatThrownBy(() -> PushSettings.from(
                        environment(KEYS.publicKey(), other.privateKey(), "fcm.googleapis.com")))
                .hasMessage("REMINDERS_PUSH_PUBLIC_KEY and REMINDERS_PUSH_PRIVATE_KEY do not belong together")
                .hasNoCause();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "not base64 !", "AAAA",
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", // 0
        "__________________________________________8" // larger than the group order
    })
    void aPrivateKeyThatIsNoneIsRefusedWithoutRepeatingIt(String privateKey) {
        assertThatThrownBy(() -> PushSettings.from(environment(KEYS.publicKey(), privateKey, "fcm.googleapis.com")))
                .hasMessage("REMINDERS_PUSH_PRIVATE_KEY is not a P-256 private key: 32 bytes, base64url")
                .hasNoCause();
    }

    @ParameterizedTest
    @ValueSource(strings = {"AAAA", "%%%"})
    void aPublicKeyThatIsNoneIsRefused(String publicKey) {
        assertThatThrownBy(() -> PushSettings.from(environment(publicKey, KEYS.privateKey(), "fcm.googleapis.com")))
                .hasMessage("REMINDERS_PUSH_PUBLIC_KEY is not an uncompressed P-256 public key: 65 bytes, base64url");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "*", "*.", "https://fcm.googleapis.com", "a.com,,b.com", "a..com"})
    void anAllowedHostListThatIsNoneIsRefused(String hosts) {
        assertThatThrownBy(() -> PushSettings.from(environment(KEYS.publicKey(), KEYS.privateKey(), hosts)))
                .hasMessageStartingWith("REMINDERS_PUSH_ALLOWED_HOSTS");
    }

    @ParameterizedTest
    @ValueSource(strings = {"reminders@example.com", "mailto:", "mailto:a b@example.com", "http://example.com", "https://"})
    void aSubjectThatIsNeitherMailNorHttpsIsRefused(String subject) {
        var environment = environment(KEYS.publicKey(), KEYS.privateKey(), "a.com")
                .withProperty("reminders.push.subject", subject);

        assertThatThrownBy(() -> PushSettings.from(environment))
                .hasMessage("REMINDERS_PUSH_SUBJECT must be mailto:name@domain or an https: address");
    }

    /** Only such a service may be on an internal address. */
    @Test
    void anOwnServiceIsOneNamedWithItsPort() {
        var settings = new PushSettings("", "", "", List.of("localhost:8443", "localhost:443", "push.example.com"));

        assertThat(settings.isOwnService(URI.create("https://LocalHost:8443/a"))).isTrue();
        assertThat(settings.isOwnService(URI.create("https://localhost/a"))).isTrue();
        assertThat(settings.isOwnService(URI.create("https://localhost:8444/a"))).isFalse();
        assertThat(settings.isOwnService(URI.create("https://push.example.com/a"))).isFalse();
    }

    @Test
    void theTextFormShowsNoKey() {
        var settings = PushSettings.from(environment(KEYS.publicKey(), KEYS.privateKey(), "fcm.googleapis.com"));

        assertThat(settings.toString()).doesNotContain(KEYS.privateKey());
    }
}
