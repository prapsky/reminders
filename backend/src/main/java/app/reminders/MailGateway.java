package app.reminders;

interface MailGateway {
    /** Blocks until the mail is taken. Throws {@link MailNotSentException}. */
    void send(String to, String subject, String text);
}
