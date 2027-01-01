package app.reminders;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import tools.jackson.databind.json.JsonMapper;

/** The message of web push: its text, its encryption (RFC 8291, aes128gcm) and the VAPID proof (RFC 8292). */
final class WebPush {
    /** A push service takes 4096 bytes: less the header (86), the tag (16) and the record's end mark (1). */
    static final int MAX_MESSAGE = 4096 - 86 - 16 - 1;

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final SecureRandom RANDOM = new SecureRandom();

    private WebPush() {}

    /** The JSON of the contract. A description too long to fit is cut, at a whole character, and ends in "…". */
    static byte[] message(String title, String description, String tag) {
        String body = description;
        while (true) {
            var message = new LinkedHashMap<String, String>();
            message.put("title", title);
            if (body != null) {
                message.put("body", body);
            }
            message.put("tag", tag);
            byte[] bytes = JSON.writeValueAsBytes(message);
            if (bytes.length <= MAX_MESSAGE) {
                return bytes;
            }
            // one character takes at most 6 bytes of JSON, so this many must go at least
            int kept = body.codePointCount(0, body.length()) - 1 - Math.max(1, (bytes.length - MAX_MESSAGE) / 6);
            body = body.substring(0, body.offsetByCodePoints(0, Math.max(0, kept))) + "…";
        }
    }

    /** A request body for this browser, with a new key pair and salt, as every message needs. */
    static byte[] encrypt(byte[] message, String p256dh, String auth) throws GeneralSecurityException {
        var generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        var pair = generator.generateKeyPair();
        var salt = new byte[16];
        RANDOM.nextBytes(salt);
        var decoder = Base64.getUrlDecoder();
        return encrypt(message, decoder.decode(p256dh), decoder.decode(auth), pair.getPrivate(),
                uncompressed(((ECPublicKey) pair.getPublic()).getW()), salt);
    }

    static byte[] encrypt(byte[] message, byte[] browserKey, byte[] auth, PrivateKey ownKey, byte[] ownPublic,
            byte[] salt) throws GeneralSecurityException {
        var point = P256.point(Base64.getUrlEncoder().withoutPadding().encodeToString(browserKey));
        var agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(ownKey);
        agreement.doPhase(
                KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(point, P256.CURVE)), true);
        byte[] input = expand(hmac(auth, agreement.generateSecret()),
                concat(ascii("WebPush: info\0"), browserKey, ownPublic), 32);
        byte[] key = hmac(salt, input);
        var cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(
                Cipher.ENCRYPT_MODE,
                new SecretKeySpec(expand(key, ascii("Content-Encoding: aes128gcm\0"), 16), "AES"),
                new GCMParameterSpec(128, expand(key, ascii("Content-Encoding: nonce\0"), 12)));
        // one record, so it ends with the mark of the last one
        byte[] sealed = cipher.doFinal(concat(message, new byte[] {2}));
        return ByteBuffer.allocate(16 + 4 + 1 + ownPublic.length + sealed.length)
                .put(salt)
                .putInt(4096)
                .put((byte) ownPublic.length)
                .put(ownPublic)
                .put(sealed)
                .array();
    }

    /** The Authorization header: a token for this push service, signed with the server's key. */
    static String authorization(String audience, PushSettings settings, Instant now)
            throws GeneralSecurityException {
        var claims = Map.of("aud", audience, "exp", now.plusSeconds(12 * 3600).getEpochSecond(),
                "sub", settings.subject());
        String unsigned = base64url(ascii("{\"typ\":\"JWT\",\"alg\":\"ES256\"}")) + "."
                + base64url(JSON.writeValueAsBytes(claims));
        var signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initSign(settings.signingKey());
        signature.update(ascii(unsigned));
        return "vapid t=" + unsigned + "." + base64url(signature.sign()) + ", k=" + settings.publicKey();
    }

    private static String base64url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static byte[] uncompressed(ECPoint point) {
        var out = new byte[65];
        out[0] = 4;
        copy32(point.getAffineX().toByteArray(), out, 1);
        copy32(point.getAffineY().toByteArray(), out, 33);
        return out;
    }

    /** A number's bytes may have a leading zero, or be fewer than 32. */
    private static void copy32(byte[] number, byte[] out, int at) {
        int length = Math.min(number.length, 32);
        System.arraycopy(number, number.length - length, out, at + 32 - length, length);
    }

    /** HKDF-Expand (RFC 5869) for up to one block. */
    private static byte[] expand(byte[] key, byte[] info, int length) throws GeneralSecurityException {
        return Arrays.copyOf(hmac(key, concat(info, new byte[] {1})), length);
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] concat(byte[]... parts) {
        var out = ByteBuffer.allocate(Arrays.stream(parts).mapToInt(part -> part.length).sum());
        for (byte[] part : parts) {
            out.put(part);
        }
        return out.array();
    }
}
