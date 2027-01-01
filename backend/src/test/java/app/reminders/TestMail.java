package app.reminders;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.turbo.TurboFilter;
import ch.qos.logback.core.spi.FilterReply;
import com.icegreen.greenmail.user.GreenMailUser;
import com.icegreen.greenmail.user.UserException;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.LoggerFactory;
import org.slf4j.Marker;

/**
 * The mail catcher of the local start and the tests: an SMTP server on 127.0.0.1 that takes mail for any address,
 * passes nothing on, and writes each mail as readable text to a file of its own.
 */
public final class TestMail implements AutoCloseable {
    private final GreenMail server =
            new GreenMail(new ServerSetup(0, "127.0.0.1", ServerSetup.PROTOCOL_SMTP).dynamicPort());

    private final Path folder;

    private TestMail(Path folder) {
        this.folder = folder;
    }

    public static TestMail start(Path folder) {
        var mail = new TestMail(folder);
        // the server's threads are daemons like their starter, so a failed local start still ends the process
        var starter = new Thread(mail.server::start);
        starter.setDaemon(true);
        starter.start();
        try {
            starter.join();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        var users = mail.server.getManagers().getUserManager();
        users.setMessageDeliveryHandler((message, recipient) -> {
            // here, not at the start: Spring Boot's logging setup, which may come in between, drops filters
            keepAddressesOutOfTheLog();
            write(folder, recipient.getEmail(), message.getMessage());
            GreenMailUser user = users.getUserByEmail(recipient.getEmail());
            return user != null ? user : users.createUser(recipient.getEmail(), recipient.getEmail(), "unused");
        });
        return mail;
    }

    public int port() {
        return server.getSmtp().getPort();
    }

    /** Every mail caught so far, as the text of its file, oldest first. */
    public List<String> mails() {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (var files = Files.list(folder)) {
            var mails = new ArrayList<String>();
            for (Path file : files.sorted().toList()) {
                mails.add(Files.readString(file));
            }
            return mails;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Accepts a sign-in with these and no other. */
    void acceptSignIn(String username, String password) throws UserException {
        var users = server.getManagers().getUserManager();
        users.createUser(username, username, password);
    }

    /** Like the database settings: system properties, so a mail provider named in the shell is not used. */
    public static void useSettings(int port) {
        System.setProperty("reminders.mail.host", "127.0.0.1");
        System.setProperty("reminders.mail.port", String.valueOf(port));
        System.setProperty("reminders.mail.encryption", "none");
        System.setProperty("reminders.mail.username", "");
        System.setProperty("reminders.mail.password", "");
        System.setProperty("reminders.mail.from", "reminders@localhost.localdomain");
        System.setProperty("reminders.site.url", "http://localhost:8080"); // what the links in the mails start with
    }

    /**
     * The library reports a failed delivery twice, both times with the recipient's address. The first report becomes
     * one line with the kind of failure only, the second is dropped. Its other log lines stay.
     */
    private static void keepAddressesOutOfTheLog() {
        var logging = (LoggerContext) LoggerFactory.getILoggerFactory();
        if (!logging.getTurboFilterList().contains(DELIVERY_REPORTS)) {
            logging.addTurboFilter(DELIVERY_REPORTS);
        }
    }

    private static final TurboFilter DELIVERY_REPORTS = new TurboFilter() {
        @Override
        public FilterReply decide(
                Marker marker, Logger logger, Level level, String format, Object[] params, Throwable thrown) {
            if (!logger.getName().startsWith("com.icegreen.greenmail.smtp.")
                    || format == null || !format.startsWith("Can not deliver ")) {
                return FilterReply.NEUTRAL;
            }
            if (params != null && params[params.length - 1] instanceof Throwable failure) {
                while (failure.getCause() != null) {
                    failure = failure.getCause();
                }
                LoggerFactory.getLogger(TestMail.class)
                        .error("A mail could not be delivered: {}", failure.getClass().getSimpleName());
            }
            return FilterReply.DENY;
        }
    };

    private static void write(Path folder, String to, MimeMessage mail) throws MessagingException {
        try {
            Files.createDirectories(folder);
            Files.writeString(
                    Files.createTempFile(folder, System.currentTimeMillis() + "-", ".txt"),
                    "To: " + to + "\nFrom: " + mail.getFrom()[0] + "\nSubject: " + mail.getSubject() + "\n\n"
                            + mail.getContent().toString().replace("\r\n", "\n") + "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void close() {
        server.stop();
    }
}
