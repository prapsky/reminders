package app.reminders;

/** Carries no cause: a mail library's message can hold the address. */
class MailNotSentException extends RuntimeException {
    MailNotSentException(String reason) {
        super("The mail was not sent: " + reason);
    }
}
