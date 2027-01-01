package app.reminders;

import java.util.LinkedHashMap;
import java.util.Map;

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
     * @throws ApiException naming every invalid field
     */
    PushSubscription toInput(PushSettings settings) {
        var fields = new LinkedHashMap<String, String>();
        String address = text(fields, "endpoint", endpoint);
        if (address.length() > MAX_ENDPOINT) {
            fields.put("endpoint", "too_long");
        } else if (!address.isEmpty() && !settings.allows(address)) {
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
}
