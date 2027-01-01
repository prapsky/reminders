package app.reminders;

interface MailGateway extends MailAddressRule {
    /** Blocks until the mail is taken. Throws {@link MailNotSentException}. */
    void send(String to, String subject, String text);
}
