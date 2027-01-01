package app.reminders.application.account;

import app.reminders.domain.Refusal;
import app.reminders.domain.account.Credentials;

public interface SignInUseCase {
    /** The version is that of the password that was checked. */
    record SignedInUser(long id, String email, int passwordVersion) {}

    /** Throws {@link Refusal.WrongCredentials} or {@link Refusal.TooManyAttempts}. */
    SignedInUser check(Credentials credentials, String address);
}
