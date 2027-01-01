package app.reminders;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** An email and a password, with the field rules that signing up and signing in share. */
record Credentials(String email, String password) {
    // shape only: something@domain.tld, without spaces or control characters (PostgreSQL refuses U+0000)
    private static final Pattern EMAIL =
            Pattern.compile("[^@\\p{Z}\\p{C}]+@[^@.\\p{Z}\\p{C}]+(\\.[^@.\\p{Z}\\p{C}]+)+");

    Credentials {
        email = Spaces.strip(email); // the password is never stripped
        password = password == null ? "" : password;
    }

    /** Field to field code, for every invalid field. */
    Map<String, String> invalidFields() {
        return invalidFields(false);
    }

    /** As above, and the address must be one the mailer takes. Signing in does not ask: older accounts stay. */
    Map<String, String> invalidSignUpFields() {
        return invalidFields(true);
    }

    private Map<String, String> invalidFields(boolean signingUp) {
        var fields = new LinkedHashMap<String, String>();
        if (email.isEmpty()) {
            fields.put("email", "missing");
        } else if (email.codePointCount(0, email.length()) > 254) {
            fields.put("email", "too_long");
        } else if (!EMAIL.matcher(email).matches() || signingUp && !MailSettings.isOneAddress(email)) {
            fields.put("email", "not_valid");
        }
        if (password.isEmpty()) {
            fields.put("password", "missing");
        } else if (password.codePointCount(0, password.length()) < 8) {
            fields.put("password", "too_short");
        } else if (password.getBytes(StandardCharsets.UTF_8).length > 72) { // bcrypt ignores the rest
            fields.put("password", "too_long");
        }
        return fields;
    }

    @Override
    public String toString() {
        return "Credentials"; // no log may hold a password
    }
}
