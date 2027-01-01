package app.reminders;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import org.springframework.core.env.Environment;

/**
 * The site's own address, which links in mails start with (PLAN.md decision 47). Never taken from a request: its
 * Host header can be forged.
 */
record SiteSettings(String url) {
    private static final List<String> THIS_COMPUTER = List.of("localhost", "127.0.0.1", "[::1]");

    /** @throws IllegalStateException saying what to set; it never repeats the value */
    static SiteSettings from(Environment environment) {
        String value = environment.getProperty("reminders.site.url", "").strip();
        if (value.isEmpty()) {
            throw new IllegalStateException(
                    "Site settings are missing. Set the environment variables REMINDERS_SITE_URL");
        }
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost(); // null for anything that is not scheme://host
            int port = uri.getPort();
            if (host != null && port != 0 && port <= 65535
                    && (scheme.equals("https") || scheme.equals("http") && THIS_COMPUTER.contains(host))
                    && uri.getRawUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null
                    && (uri.getRawPath().isEmpty() || uri.getRawPath().equals("/"))) {
                return new SiteSettings(scheme + "://" + uri.getRawAuthority());
            }
        } catch (URISyntaxException e) {
            // refused below: its message would repeat the value
        }
        throw new IllegalStateException("REMINDERS_SITE_URL must be the site's address, such as "
                + "https://reminders.example.com, without a path; http only for localhost");
    }
}
