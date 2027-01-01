package app.reminders;

import static app.reminders.TestPushKeys.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PhoneRequestTest {
    private static final List<String> HOSTS = List.of(
            "fcm.googleapis.com", "web.push.apple.com", "*.push.apple.com", "updates.push.services.mozilla.com",
            "*.notify.windows.com", "localhost:8443");
    private static final PushSettings SETTINGS = new PushSettings("", "", "", HOSTS);
    private static final String ENDPOINT = "https://fcm.googleapis.com/fcm/send/abc:DEF-1_2";
    private static final String P256DH = TestPushKeys.generate().publicKey(); // a browser's is such a point too
    private static final String AUTH = text(new byte[16]);

    private static Map<String, String> fields(String endpoint, String p256dh, String auth) {
        var request = new PhoneRequest(endpoint, new PhoneRequest.Keys(p256dh, auth));
        return catchThrowableOfType(ApiException.class, () -> request.toInput(SETTINGS)).fields;
    }

    @ParameterizedTest
    @ValueSource(strings = {
        ENDPOINT,
        "https://web.push.apple.com/QGx",
        "https://api.push.apple.com/3/device/1",
        "https://a.b.push.apple.com/x",
        "https://updates.push.services.mozilla.com/wpush/v2/gAAA",
        "https://wns2-by3p.notify.windows.com/w/?token=BQYAAAB%2bdf%3d",
        "https://FCM.GoogleApis.com/fcm/send/a",
        "https://fcm.googleapis.com:443/fcm/send/a",
        "https://localhost:8443/push/1"
    })
    void anEndpointOnAnAllowedHostIsTakenAsSent(String endpoint) {
        var request = new PhoneRequest(" " + endpoint + " ", new PhoneRequest.Keys(P256DH, AUTH));

        assertThat(request.toInput(SETTINGS)).isEqualTo(new PushSubscription(endpoint, P256DH, AUTH));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        // scheme
        "http://fcm.googleapis.com/a", "HTTPS://fcm.googleapis.com/a", "ftp://fcm.googleapis.com/a",
        "fcm.googleapis.com/a", "//fcm.googleapis.com/a", "https:/fcm.googleapis.com/a",
        // host
        "https://example.com/a", "https://evilpush.apple.com/a", "https://push.apple.com/a",
        "https://.push.apple.com/a", "https://a..push.apple.com/a", "https://notify.windows.com/a",
        "https://fcm.googleapis.com.evil.com/a", "https://xfcm.googleapis.com/a", "https://fcm.googleapis.com./a",
        "https://127.0.0.1/a", "https://169.254.169.254/a", "https://[::1]/a", "https://localhost/a",
        // user info, port
        "https://user@fcm.googleapis.com/a", "https://fcm.googleapis.com@evil.com/a",
        "https://evil.com@fcm.googleapis.com/a", "https://fcm.googleapis.com:8443/a",
        "https://fcm.googleapis.com:80/a", "https://fcm.googleapis.com:/a", "https://localhost:8444/a",
        // what two parsers could read differently
        "https://evil.com\\@fcm.googleapis.com/a", "https://fcm.googleapis.com\\.evil.com/a",
        "https://fcm.googleapis.com%2eevil.com/a", "https://fcm.googleapis.com?@evil.com/a",
        "https://evil.com#@fcm.googleapis.com/a", "https://fcm.googleapis.com/a#b", "https://fcm.googleapis.com/a b",
        "https://fcm.googleapis.com/a\tb", "https://fcm.googleapis.com/a\u0000", "https://fcm.googleapis.com/é",
        "https://fcm.googleapis\u3002com/a", "https://fcm.googleapis.com/a\\b",
        // not a URL, or none that Java takes
        "https://fcm.googleapis.com/a%zz", "https://fcm.googleapis.com/a|b", "https://",
        // no path
        "https://fcm.googleapis.com"
    })
    void anyOtherEndpointIsNotValid(String endpoint) {
        assertThat(fields(endpoint, P256DH, AUTH)).containsExactly(Map.entry("endpoint", "not_valid"));
    }

    @Test
    void anEndpointHasAtMost2048Characters() {
        var longest = ENDPOINT + "a".repeat(2048 - ENDPOINT.length());

        new PhoneRequest(longest, new PhoneRequest.Keys(P256DH, AUTH)).toInput(SETTINGS);
        assertThat(fields(longest + "a", P256DH, AUTH)).containsExactly(Map.entry("endpoint", "too_long"));
    }

    @Test
    void whatIsNotSentIsMissing() {
        var all = Map.of("endpoint", "missing", "keys.p256dh", "missing", "keys.auth", "missing");

        assertThat(fields(null, null, null)).isEqualTo(all);
        assertThat(fields("  ", "", " ")).isEqualTo(all);
        assertThat(catchThrowableOfType(ApiException.class, () -> new PhoneRequest(null, null).toInput(SETTINGS))
                        .fields)
                .isEqualTo(all);
    }

    @Test
    void theP256dhIsAnUncompressedPointOfTheCurve() {
        byte[] point = Base64.getUrlDecoder().decode(P256DH);
        byte[] offCurve = point.clone();
        offCurve[64] ^= 1;
        byte[] compressedForm = point.clone();
        compressedForm[0] = 2;
        byte[] zero = new byte[65];
        zero[0] = 4;
        byte[] large = point.clone();
        java.util.Arrays.fill(large, 1, 33, (byte) 0xff); // x above the field

        for (var bad : List.of(
                text(offCurve), text(compressedForm), text(zero), text(large), text(new byte[64]), P256DH + "=",
                Base64.getEncoder().withoutPadding().encodeToString(offCurve), "!".repeat(87))) {
            assertThat(fields(ENDPOINT, bad, AUTH)).as(bad).containsExactly(Map.entry("keys.p256dh", "not_valid"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "AAAA", "AAAAAAAAAAAAAAAAAAAA", "AAAAAAAAAAAAAAAAAAAAAAA", "AAAAAAAAAAAAAAAAAAAAAA==",
        "++++++++++++++++++++++", "AAAAAAAAAAA AAAAAAAAAA"
    })
    void theAuthIs16BytesOfBase64Url(String auth) {
        assertThat(fields(ENDPOINT, P256DH, auth)).containsExactly(Map.entry("keys.auth", "not_valid"));
    }

    @Test
    void theTextFormShowsNothingOfTheSubscription() {
        var request = new PhoneRequest(ENDPOINT, new PhoneRequest.Keys(P256DH, AUTH));

        assertThat(request.toString() + request.keys() + request.toInput(SETTINGS))
                .doesNotContain("fcm", P256DH, AUTH);
    }
}
