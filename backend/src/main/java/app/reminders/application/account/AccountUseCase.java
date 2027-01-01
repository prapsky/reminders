package app.reminders.application.account;

import app.reminders.domain.Refusal;
import app.reminders.domain.account.Credentials;

public interface AccountUseCase {
    /** Throws {@link Refusal.SessionEnded} when the user is gone. */
    String email(long userId);

    /** The new user's id. Throws {@link Refusal.EmailTaken} or {@link Refusal.TooManyAttempts}. */
    long signUp(Credentials credentials, String address);

    /** Whether the password is no longer the one of this version; true too when the user is gone. */
    boolean passwordChanged(long userId, int passwordVersion);

    /** Removes the user and everything of theirs. Nothing happens when they are gone already. */
    void delete(long userId);
}
