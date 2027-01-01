package app.reminders;

/** What the controller sees of resetting a password. */
interface PasswordResetUseCase {
    /**
     * Mails a link when the email has an account and neither limit is reached. Says nothing about which it was, and
     * returns before the account is looked at.
     */
    void requestLink(String email, String address);

    /** Throws {@link Refusal.LinkNotValid}. */
    void reset(String token, String password);
}
