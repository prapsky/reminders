package app.reminders;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** The body of PUT /api/phone, as a browser's PushSubscription writes itself. */
record PhoneRequest(String endpoint, Keys keys) {
    record Keys(String p256dh, String auth) {
        @Override
        public String toString() {
            return "Keys"; // Spring prints request bodies at debug level
        }
    }

    @Override
    public String toString() {
        return "PhoneRequest"; // the endpoint is a secret too
    }

    private static final int MAX_ENDPOINT = 2048; // real ones have a few hundred characters
    /**
     * The server will call this address, so only a form that every parser reads the same way is taken: printable
     * ASCII without backslash and fragment, a plain host name, at most a port, then a path.
     */
    private static final Pattern ENDPOINT =
            Pattern.compile("https://([A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*)(?::([1-9][0-9]{0,4}))?/[!-~&&[^\\\\#]]*");

    /**
     * @param allowedHosts as {@link PushSettings} holds them
     * @throws ApiException naming every invalid field
     */
    PushSubscription toSubscription(List<String> allowedHosts) {
        var fields = new LinkedHashMap<String, String>();
        String address = text(fields, "endpoint", endpoint);
        if (address.length() > MAX_ENDPOINT) {
            fields.put("endpoint", "too_long");
        } else if (!address.isEmpty() && !isAllowed(address, allowedHosts)) {
            fields.put("endpoint", "not_valid");
        }
        String p256dh = text(fields, "keys.p256dh", keys == null ? null : keys.p256dh());
        if (!p256dh.isEmpty() && P256.point(p256dh) == null) {
            fields.put("keys.p256dh", "not_valid");
        }
        String auth = text(fields, "keys.auth", keys == null ? null : keys.auth());
        if (!auth.isEmpty() && P256.decode(auth, 16) == null) {
            fields.put("keys.auth", "not_valid");
        }
        if (!fields.isEmpty()) {
            throw ApiException.invalid(fields);
        }
        return new PushSubscription(address, p256dh, auth);
    }

    /** Without outer spaces; "", with the field named, when not sent. */
    private static String text(Map<String, String> fields, String field, String raw) {
        String text = raw == null ? "" : raw.strip();
        if (text.isEmpty()) {
            fields.put(field, "missing");
        }
        return text;
    }

    private static boolean isAllowed(String address, List<String> allowedHosts) {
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
}
