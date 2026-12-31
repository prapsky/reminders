package app.reminders;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.core.env.Environment;

/** Where mail goes (PLAN.md decision 12): plain SMTP. Username and password are empty for a server without them. */
record MailSettings(String host, int port, String username, String password, Encryption encryption, String from) {
    enum Encryption { NONE, STARTTLS, TLS }

    /** @throws IllegalStateException saying what to set; it never repeats a value */
    static MailSettings from(Environment environment) {
        String missing = Stream.of("host", "port", "from", "encryption")
                .filter(name -> value(environment, name).isEmpty())
                .map(MailSettings::variable)
                .collect(Collectors.joining(", "));
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Mail settings are missing. Set the environment variables " + missing);
        }
        String host = value(environment, "host");
        String port = value(environment, "port");
        if (!port.matches("[1-9][0-9]{0,4}") || Integer.parseInt(port) > 65535) {
            throw new IllegalStateException(variable("port") + " must be a port number, 1 to 65535");
        }
        String encryptionName = value(environment, "encryption").toUpperCase(Locale.ROOT);
        Encryption encryption = Stream.of(Encryption.values())
                .filter(e -> e.name().equals(encryptionName))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        variable("encryption") + " must be starttls, tls or none"));
        String from = value(environment, "from");
        if (!isOneAddress(from)) {
            throw new IllegalStateException(variable("from") + " must be one email address, without a name");
        }
        String username = value(environment, "username");
        String password = environment.getProperty("reminders.mail.password", ""); // spaces may be part of it
        if (username.isEmpty() != password.isEmpty()) {
            throw new IllegalStateException(
                    "Set both " + variable("username") + " and " + variable("password") + ", or neither");
        }
        if (encryption == Encryption.NONE && !username.isEmpty()
                && !List.of("localhost", "127.0.0.1", "::1").contains(host)) {
            throw new IllegalStateException(variable("encryption")
                    + " must not be none with a password, except for a server on this computer");
        }
        return new MailSettings(host, Integer.parseInt(port), username, password, encryption, from);
    }

    /** Exactly one plain address: no name, no list or group, and no line break to add a header with. */
    static boolean isOneAddress(String text) {
        if (text.chars().anyMatch(Character::isISOControl)) {
            return false;
        }
        try {
            var address = new InternetAddress(text, true);
            return !address.isGroup() && address.getAddress().equals(text);
        } catch (AddressException e) {
            return false;
        }
    }

    private static String value(Environment environment, String name) {
        return environment.getProperty("reminders.mail." + name, "").strip();
    }

    private static String variable(String name) {
        return "REMINDERS_MAIL_" + name.toUpperCase(Locale.ROOT);
    }

    @Override
    public String toString() {
        return "MailSettings"; // the password must not reach a log
    }
}
