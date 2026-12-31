package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import ch.qos.logback.classic.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** The application's real SMTP code against the catcher, and against servers that misbehave. */
@ExtendWith(OutputCaptureExtension.class)
class MailerTest {
    private static final String FIRST = "first@example.com";
    private static final String SECOND = "second@example.com";

    @TempDir
    Path folder;

    private TestMail catcher;

    @BeforeEach
    void startCatcher() {
        catcher = TestMail.start(folder);
    }

    @AfterEach
    void stopCatcher() {
        catcher.close();
    }

    private static Mailer mailer(int port, MailSettings.Encryption encryption, String username, String password) {
        return new Mailer(
                new MailSettings("127.0.0.1", port, username, password, encryption, "sender@example.com"),
                Duration.ofSeconds(2));
    }

    private Mailer mailer() {
        return mailer(catcher.port(), MailSettings.Encryption.NONE, "", "");
    }

    private List<String> mails() throws IOException {
        var texts = new ArrayList<String>();
        try (var files = Files.list(folder)) {
            for (var file : files.sorted().toList()) {
                texts.add(Files.readString(file));
            }
        }
        return texts;
    }

    @Test
    void aMailToEachOfTwoAddressesArrivesAsReadableText() throws Exception {
        mailer().send(FIRST, "First subject", "Open http://localhost:8080/reset-password#token=abc=\n.\nGrüße");
        mailer().send(SECOND, "Zweite Grüße", "Second body");

        assertThat(mails()).containsExactlyInAnyOrder(
                "To: first@example.com\nFrom: sender@example.com\nSubject: First subject\n\n"
                        + "Open http://localhost:8080/reset-password#token=abc=\n.\nGrüße\n",
                "To: second@example.com\nFrom: sender@example.com\nSubject: Zweite Grüße\n\nSecond body\n");
    }

    @Test
    void signsInWithTheUsernameAndPassword() throws Exception {
        catcher.acceptSignIn("account@example.com", "test-password");

        var wrong = mailer(catcher.port(), MailSettings.Encryption.NONE, "account@example.com", "wrong-password");
        assertThatThrownBy(() -> wrong.send(FIRST, "s", "b")).isInstanceOf(MailNotSentException.class);
        mailer(catcher.port(), MailSettings.Encryption.NONE, "account@example.com", "test-password")
                .send(SECOND, "s", "b");

        assertThat(mails()).singleElement().asString().startsWith("To: second@example.com\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "first@example.com\r\nBcc: second@example.com",
        "first@example.com\n second@example.com",
        "first@example.com,second@example.com",
        "group:first@example.com,second@example.com;",
        "Name <first@example.com>",
        " first@example.com",
        ""
    })
    void anAddressThatIsNotExactlyOneAddressSendsNothing(String address) throws Exception {
        assertThatThrownBy(() -> mailer().send(address, "s", "b"))
                .isInstanceOf(MailNotSentException.class)
                .hasMessage("The mail was not sent: the address is not valid")
                .hasNoCause();

        assertThat(mails()).isEmpty();
    }

    @Test
    void aSubjectWithALineBreakSendsNothing() throws Exception {
        assertThatThrownBy(() -> mailer().send(FIRST, "s\r\nBcc: " + SECOND, "b"))
                .isInstanceOf(MailNotSentException.class);

        assertThat(mails()).isEmpty();
    }

    @Test
    void aRefusedMailLeavesNoAddressSubjectOrBodyInTheErrorOrTheLog(CapturedOutput output) throws Exception {
        try (var server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var refusing = CompletableFuture.runAsync(() -> refuseTheRecipient(server));
            var mailer = mailer(server.getLocalPort(), MailSettings.Encryption.NONE, "", "");

            var error = org.assertj.core.api.Assertions.catchThrowable(
                    () -> mailer.send(FIRST, "private subject", "private body"));

            var trace = new StringWriter();
            error.printStackTrace(new PrintWriter(trace));
            assertThat(error).isInstanceOf(MailNotSentException.class).hasNoCause();
            assertThat(trace.toString() + output).doesNotContain(FIRST, "private subject", "private body");
            refusing.get();
        }
    }

    /** Answers like a provider that repeats the address in its refusal. */
    private static void refuseTheRecipient(ServerSocket server) {
        try (var socket = server.accept();
                var in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                var out = new PrintWriter(socket.getOutputStream(), false, StandardCharsets.UTF_8)) {
            reply(out, "220 ready");
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                reply(out, line.startsWith("RCPT") ? "550 <" + FIRST + "> is unknown" : "250 ok");
            }
        } catch (IOException e) {
            // the client hung up
        }
    }

    private static void reply(PrintWriter out, String line) {
        out.print(line + "\r\n");
        out.flush();
    }

    @Test
    void aCatcherThatCannotWriteRefusesTheMailAndLogsOneLineWithoutIt(CapturedOutput output) throws Exception {
        var library = (ch.qos.logback.classic.Logger) LoggerFactory.getLogger("com.icegreen.greenmail");
        var level = library.getLevel();
        library.setLevel(Level.INFO); // the application's default; a test run without Spring logs the protocol too
        var notAFolder = Files.createFile(folder.resolve("not-a-folder"));
        try (var broken = TestMail.start(notAFolder)) {
            var mailer = mailer(broken.port(), MailSettings.Encryption.NONE, "", "");

            assertThatThrownBy(() -> mailer.send(FIRST, "private subject", "private body"))
                    .isInstanceOf(MailNotSentException.class);

            assertThat(output.toString())
                    .containsOnlyOnce("A mail could not be delivered: FileAlreadyExistsException")
                    .doesNotContain(FIRST, "private subject", "private body", "\tat ");
        } finally {
            library.setLevel(level);
        }
    }

    @Test
    void aServerThatSaysNothingIsGivenUpOn() throws Exception {
        try (var silent = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var mailer = mailer(silent.getLocalPort(), MailSettings.Encryption.NONE, "", "");
            long start = System.nanoTime();

            assertThatThrownBy(() -> mailer.send(FIRST, "s", "b")).isInstanceOf(MailNotSentException.class);

            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(8));
        }
    }

    @Test
    void connectingReadingAndWritingAreAllLimited() {
        var settings = new MailSettings(
                "smtp.example.com", 587, "", "", MailSettings.Encryption.STARTTLS, "sender@example.com");

        assertThat(new Mailer(settings).properties())
                .containsEntry("mail.smtp.connectiontimeout", "10000")
                .containsEntry("mail.smtp.timeout", "10000")
                .containsEntry("mail.smtp.writetimeout", "10000");
    }

    @Test
    void startTlsSendsNothingToAServerThatDoesNotOfferIt() throws Exception {
        var mailer = mailer(catcher.port(), MailSettings.Encryption.STARTTLS, "", "");

        assertThatThrownBy(() -> mailer.send(FIRST, "s", "b")).isInstanceOf(MailNotSentException.class);

        assertThat(mails()).isEmpty();
    }

    @Test
    void tlsBeginsWithAHandshake() throws Exception {
        try (var server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var firstByte = CompletableFuture.supplyAsync(() -> {
                try (Socket socket = server.accept()) {
                    return socket.getInputStream().read();
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            });
            var mailer = mailer(server.getLocalPort(), MailSettings.Encryption.TLS, "", "");

            assertThatThrownBy(() -> mailer.send(FIRST, "s", "b")).isInstanceOf(MailNotSentException.class);

            assertThat(firstByte.get()).isEqualTo(22); // the TLS handshake record
        }
    }
}
