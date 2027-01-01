package app.reminders;

/** What a service needs of the mail server. */
interface MailGateway {
    /** Blocks until the mail is taken. Throws {@link MailNotSentException}. */
    void send(String to, String subject, String text);
}
