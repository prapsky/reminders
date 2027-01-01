package app.loadtest;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.regex.Pattern;

/** Which database addresses the load test takes: one form, naming this computer, with no settings added. */
final class LocalDatabase {
    // an allow list: everything the driver could read another host from (a list, a missing host, ?PGHOST=) is no match
    private static final Pattern URL = Pattern.compile(
            "jdbc:postgresql://(localhost|127\\.0\\.0\\.1|\\[::1\\])(:[0-9]{1,5})?/[A-Za-z0-9_-]+");

    /** @throws IllegalArgumentException for every other address; it does not repeat it, as it may hold a password */
    static void require(String url) {
        var parts = URL.matcher(url == null ? "" : url);
        if (!parts.matches() || parts.group(1).equals("localhost") && !localhostIsThisComputer()) {
            throw new IllegalArgumentException("Refused: the database must be on this computer, written as "
                    + "jdbc:postgresql://localhost:PORT/NAME (or 127.0.0.1, or [::1]) with nothing after the name");
        }
    }

    private static boolean localhostIsThisComputer() {
        try {
            return Arrays.stream(InetAddress.getAllByName("localhost")).allMatch(InetAddress::isLoopbackAddress);
        } catch (UnknownHostException e) {
            return false;
        }
    }
}
