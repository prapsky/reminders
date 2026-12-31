package app.reminders;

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

/**
 * The mail catcher of the local start and the tests: an SMTP server on 127.0.0.1 that takes mail for any address,
 * passes nothing on, and writes each mail as readable text to a file of its own.
 */
public final class TestMail implements AutoCloseable {
    private final GreenMail server =
            new GreenMail(new ServerSetup(0, "127.0.0.1", ServerSetup.PROTOCOL_SMTP).dynamicPort());

    private TestMail() {}

    public static TestMail start(Path folder) {
        var mail = new TestMail();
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
            write(folder, recipient.getEmail(), message.getMessage());
            GreenMailUser user = users.getUserByEmail(recipient.getEmail());
            return user != null ? user : users.createUser(recipient.getEmail(), recipient.getEmail(), "unused");
        });
        return mail;
    }

    public int port() {
        return server.getSmtp().getPort();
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
    }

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
