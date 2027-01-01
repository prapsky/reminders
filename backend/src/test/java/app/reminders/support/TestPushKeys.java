package app.reminders.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.Properties;

/** A new P-256 pair in the text form of VAPID settings and browser subscriptions, for tests and the local start. */
public record TestPushKeys(String publicKey, String privateKey) {
    public static TestPushKeys generate() {
        try {
            var generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            var pair = generator.generateKeyPair();
            var point = ((ECPublicKey) pair.getPublic()).getW();
            var publicBytes = new byte[65];
            publicBytes[0] = 4; // uncompressed
            System.arraycopy(bytes32(point.getAffineX()), 0, publicBytes, 1, 32);
            System.arraycopy(bytes32(point.getAffineY()), 0, publicBytes, 33, 32);
            return new TestPushKeys(text(publicBytes), text(bytes32(((ECPrivateKey) pair.getPrivate()).getS())));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The pair in the file; a new one is made and written there when there is none. */
    public static TestPushKeys keptIn(Path file) {
        try {
            if (Files.notExists(file)) {
                var keys = generate();
                Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
                Files.writeString(file, "public-key=" + keys.publicKey() + "\nprivate-key=" + keys.privateKey() + "\n");
            }
            var stored = new Properties();
            try (var reader = Files.newBufferedReader(file)) {
                stored.load(reader);
            }
            return new TestPushKeys(stored.getProperty("public-key", ""), stored.getProperty("private-key", ""));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String text(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static byte[] bytes32(BigInteger number) {
        byte[] signed = number.toByteArray(); // may have a leading zero byte, or be shorter than 32
        var out = new byte[32];
        int length = Math.min(signed.length, 32);
        System.arraycopy(Arrays.copyOfRange(signed, signed.length - length, signed.length), 0, out, 32 - length, length);
        return out;
    }
}
