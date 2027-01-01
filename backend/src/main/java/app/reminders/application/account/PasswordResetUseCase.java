package app.reminders.application.account;

import app.reminders.domain.Refusal;

public interface PasswordResetUseCase {
    /**
     * Mails a link when the email has an account and neither limit is reached. Says nothing about which it was, and
     * returns before the account is looked at.
     */
    void requestLink(String email, String address);

    /** Throws {@link Refusal.LinkNotValid}. */
    void reset(String token, String password);
}
