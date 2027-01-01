package app.reminders.application.account;

/** The mailer's own rule for an address, which sign-up asks before it makes an account. */
public interface MailAddressRule {
    /** Whether this is one address that mail can be sent to. */
    boolean accepts(String address);
}
