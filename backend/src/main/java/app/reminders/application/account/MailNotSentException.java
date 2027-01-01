package app.reminders.application.account;

/** Carries no cause: a mail library's message can hold the address. */
public class MailNotSentException extends RuntimeException {
    public MailNotSentException(String reason) {
        super("The mail was not sent: " + reason);
    }
}
