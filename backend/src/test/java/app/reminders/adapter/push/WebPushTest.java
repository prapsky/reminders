package app.reminders.adapter.push;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.domain.notification.P256;
import app.reminders.support.TestPushKeys;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.ECPrivateKeySpec;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class WebPushTest {
    private static byte[] bytes(String base64url) {
        return Base64.getUrlDecoder().decode(base64url);
    }

    private static ECPrivateKey privateKey(String base64url) throws Exception {
        return (ECPrivateKey) KeyFactory.getInstance("EC")
                .generatePrivate(new ECPrivateKeySpec(new BigInteger(1, bytes(base64url)), P256.CURVE));
    }

    /** RFC 8291, section 5 and appendix A. */
    @Test
    void encryptsThePublishedExample() throws Exception {
        byte[] body = WebPush.encrypt(
                "When I grow up, I want to be a watermelon".getBytes(StandardCharsets.UTF_8),
                bytes("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4"),
                bytes("BTBZMqHH6r4Tts7J_aSIgg"),
                privateKey("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw"),
                bytes("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8"),
                bytes("DGv6ra1nlYgDCS1FRnbzlw"));

        assertThat(TestPushKeys.text(body)).isEqualTo(
                "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8"
                        + "wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");
    }

    @Test
    void theMessageHasTitleBodyAndTag() {
        assertThat(utf8(WebPush.message("Dentist", "Bring the card", "reminder-1-60")))
                .isEqualTo("{\"title\":\"Dentist\",\"body\":\"Bring the card\",\"tag\":\"reminder-1-60\"}");
    }

    @Test
    void withoutADescriptionThereIsNoBody() {
        assertThat(utf8(WebPush.message("Dentist", null, "t"))).isEqualTo("{\"title\":\"Dentist\",\"tag\":\"t\"}");
    }

    @Test
    void aLongDescriptionIsCutSoThatTheMessageFits() {
        String emoji = "😀";
        byte[] message = WebPush.message(emoji.repeat(100), emoji.repeat(1000), "reminder-1-60");

        assertThat(message.length).isBetween(WebPush.MAX_MESSAGE - 8, WebPush.MAX_MESSAGE);
        assertThat(utf8(message)).contains(emoji + "…\",\"tag\"").doesNotContain("�", "?…");
    }

    private static String utf8(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
