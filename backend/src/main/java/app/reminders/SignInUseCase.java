package app.reminders;

/** What the controller sees of signing in. */
interface SignInUseCase {
    /** The version is that of the password that was checked. */
    record SignedInUser(long id, String email, int passwordVersion) {}

    /** Throws {@link Refusal.WrongCredentials} or {@link Refusal.TooManyAttempts}. */
    SignedInUser check(Credentials credentials, String address);
}
