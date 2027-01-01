package app.reminders;

import java.math.BigInteger;
import java.net.URI;
import java.net.URISyntaxException;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.core.env.Environment;

/**
 * The server's VAPID key pair (PLAN.md decision 30) and the hosts a phone's endpoint may be on. A host entry is
 * {@code name} or {@code *.name}, with {@code :port} only for an endpoint on that port.
 */
record PushSettings(String publicKey, String privateKey, String subject, List<String> allowedHosts) {
    /** Who a push service may write to about this server. */
    private static final Pattern SUBJECT = Pattern.compile("mailto:[^\\s@]+@[^\\s@]+\\.[^\\s@]+|https://[^\\s/]+\\S*");
    private static final Pattern HOST =
            Pattern.compile("(\\*\\.)?[a-z0-9-]+(\\.[a-z0-9-]+)*(:[1-9][0-9]{0,4})?");

    /**
     * The server will call this address, so only a form that every parser reads the same way is taken: printable
     * ASCII without backslash and fragment, a plain host name, at most a port, then a path.
     */
    private static final Pattern ENDPOINT =
            Pattern.compile("https://([A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*)(?::([1-9][0-9]{0,4}))?/[!-~&&[^\\\\#]]*");

    /** @throws IllegalStateException saying what to set; it never repeats a key */
    static PushSettings from(Environment environment) {
        String publicKey = value(environment, "public-key");
        String privateKey = value(environment, "private-key");
        String subject = value(environment, "subject");
        String missing = Stream.of("public-key", "private-key", "subject")
                .filter(name -> value(environment, name).isEmpty())
                .map(PushSettings::variable)
                .collect(Collectors.joining(", "));
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Push settings are missing. Set the environment variables " + missing);
        }
        checkPair(publicKey, privateKey);
        if (!SUBJECT.matcher(subject).matches()) {
            throw new IllegalStateException(variable("subject") + " must be mailto:name@domain or an https: address");
        }
        List<String> hosts = Arrays.stream(value(environment, "allowed-hosts").split(",", -1))
                .map(host -> host.strip().toLowerCase(Locale.ROOT))
                .toList();
        if (!hosts.stream().allMatch(host -> HOST.matcher(host).matches())) {
            throw new IllegalStateException(variable("allowed-hosts")
                    + " must be a comma-separated list of host names, each name, *.name or name:port");
        }
        return new PushSettings(publicKey, privateKey, subject, hosts);
    }

    private static String value(Environment environment, String name) {
        return environment.getProperty("reminders.push." + name, "").strip();
    }

    private static String variable(String name) {
        return "REMINDERS_PUSH_" + name.toUpperCase(Locale.ROOT).replace('-', '_');
    }

    boolean allows(String address) {
        var parts = ENDPOINT.matcher(address);
        if (!parts.matches()) {
            return false;
        }
        String host = parts.group(1);
        String port = parts.group(2);
        try {
            // the sender will use java.net.URI: it must see the same host, and nothing else in front of the path
            var uri = new URI(address);
            if (!host.equals(uri.getHost()) || uri.getUserInfo() != null) {
                return false;
            }
        } catch (URISyntaxException e) {
            return false;
        }
        String name = host.toLowerCase(Locale.ROOT);
        return allowedHosts.stream().anyMatch(entry -> {
            int colon = entry.indexOf(':');
            boolean samePort = colon < 0
                    ? port == null || port.equals("443")
                    : entry.substring(colon + 1).equals(port);
            String wanted = colon < 0 ? entry : entry.substring(0, colon);
            // "*.a.com": the dot stays, so there is a label more and it ends at a label boundary
            return samePort && (wanted.startsWith("*.") ? name.endsWith(wanted.substring(1)) : name.equals(wanted));
        });
    }

    /** An entry naming host and port is a push service of our own, such as a fake on this computer. */
    boolean isOwnService(URI address) {
        int port = address.getPort() < 0 ? 443 : address.getPort();
        return allowedHosts.contains(address.getHost().toLowerCase(Locale.ROOT) + ":" + port);
    }

    PrivateKey signingKey() throws GeneralSecurityException {
        return signingKey(new BigInteger(1, P256.decode(privateKey, 32)));
    }

    private static PrivateKey signingKey(BigInteger number) throws GeneralSecurityException {
        return KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(number, P256.CURVE));
    }

    /** Signs with the one and verifies with the other. */
    private static void checkPair(String publicKey, String privateKey) {
        ECPoint point = P256.point(publicKey);
        if (point == null) {
            throw new IllegalStateException(
                    variable("public-key") + " is not an uncompressed P-256 public key: 65 bytes, base64url");
        }
        byte[] bytes = P256.decode(privateKey, 32);
        BigInteger number = bytes == null ? BigInteger.ZERO : new BigInteger(1, bytes);
        if (number.signum() == 0 || number.compareTo(P256.CURVE.getOrder()) >= 0) {
            throw new IllegalStateException(
                    variable("private-key") + " is not a P-256 private key: 32 bytes, base64url");
        }
        try {
            var keys = KeyFactory.getInstance("EC");
            var signature = Signature.getInstance("SHA256withECDSA");
            signature.initSign(signingKey(number));
            byte[] signed = signature.sign();
            signature.initVerify(keys.generatePublic(new ECPublicKeySpec(point, P256.CURVE)));
            if (!signature.verify(signed)) {
                throw new IllegalStateException(
                        variable("public-key") + " and " + variable("private-key") + " do not belong together");
            }
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("The push key pair could not be checked", e);
        }
    }

    @Override
    public String toString() {
        return "PushSettings"; // the private key must not reach a log
    }
}
