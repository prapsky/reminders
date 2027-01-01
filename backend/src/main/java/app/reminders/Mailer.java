package app.reminders;

import jakarta.mail.MessagingException;
import java.time.Duration;
import java.util.Properties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** Sends one plain text mail over SMTP. Logs nothing. */
@Component
class Mailer implements MailGateway {
    private final JavaMailSenderImpl sender = new JavaMailSenderImpl();
    private final String from;

    @Autowired
    Mailer(MailSettings settings) {
        this(settings, Duration.ofSeconds(10));
    }

    /** @param timeout for connecting, and for each read and write */
    Mailer(MailSettings settings, Duration timeout) {
        from = settings.from();
        sender.setHost(settings.host());
        sender.setPort(settings.port());
        sender.setDefaultEncoding("UTF-8");
        Properties properties = sender.getJavaMailProperties();
        if (!settings.username().isEmpty()) {
            sender.setUsername(settings.username());
            sender.setPassword(settings.password());
            properties.setProperty("mail.smtp.auth", "true");
        }
        for (String name : new String[] {"connectiontimeout", "timeout", "writetimeout"}) {
            properties.setProperty("mail.smtp." + name, String.valueOf(timeout.toMillis()));
        }
        boolean startTls = settings.encryption() == MailSettings.Encryption.STARTTLS;
        properties.setProperty("mail.smtp.starttls.enable", String.valueOf(startTls));
        properties.setProperty("mail.smtp.starttls.required", String.valueOf(startTls));
        properties.setProperty("mail.smtp.ssl.enable",
                String.valueOf(settings.encryption() == MailSettings.Encryption.TLS));
        properties.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        properties.setProperty("mail.from", from); // else the Message-ID names the account that runs the server
    }

    Properties properties() {
        return sender.getJavaMailProperties();
    }

    /**
     * Blocks until the server has taken the mail.
     *
     * @throws MailNotSentException when the address is not exactly one address, or the server did not take the mail
     */
    @Override
    public void send(String to, String subject, String text) {
        if (!MailSettings.isOneAddress(to)) {
            throw new MailNotSentException("the address is not valid");
        }
        if (subject.chars().anyMatch(Character::isISOControl)) {
            throw new MailNotSentException("the subject is not valid");
        }
        try {
            var message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message);
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text);
            sender.send(message);
        } catch (MessagingException | MailException e) {
            // the kind of failure only, such as SocketTimeoutException
            Throwable cause = e instanceof MailSendException failed && failed.getMessageExceptions().length > 0
                    ? failed.getMessageExceptions()[0]
                    : e;
            while (cause.getCause() != null) {
                cause = cause.getCause();
            }
            throw new MailNotSentException(cause.getClass().getSimpleName());
        }
    }
}
