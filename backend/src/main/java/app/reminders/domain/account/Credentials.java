package app.reminders.domain.account;

import app.reminders.domain.Spaces;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;

public record Credentials(String email, String password) {
    // shape only; PostgreSQL refuses U+0000, which is a control character
    private static final Pattern EMAIL =
            Pattern.compile("[^@\\p{Z}\\p{C}]+@[^@.\\p{Z}\\p{C}]+(\\.[^@.\\p{Z}\\p{C}]+)+");

    public Credentials {
        email = Spaces.strip(email);
        password = password == null ? "" : password;
    }

    public Map<String, String> invalidFields() {
        return check(null);
    }

    /** {@code mailable} is the mailer's own rule: a new account must be able to get mail. */
    public Map<String, String> invalidSignUpFields(Predicate<String> mailable) {
        return check(mailable);
    }

    private Map<String, String> check(Predicate<String> mailable) {
        var fields = new LinkedHashMap<String, String>();
        if (email.isEmpty()) {
            fields.put("email", "missing");
        } else if (email.codePointCount(0, email.length()) > 254) {
            fields.put("email", "too_long");
        } else if (!EMAIL.matcher(email).matches() || mailable != null && !mailable.test(email)) {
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
