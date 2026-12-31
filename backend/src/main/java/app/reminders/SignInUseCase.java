package app.reminders;

/** What the controller sees of signing in. */
interface SignInUseCase {
    record SignedInUser(long id, String email) {}

    /** Throws {@link Refusal.WrongCredentials} or {@link Refusal.TooManyAttempts}. */
    SignedInUser check(Credentials credentials, String address);
}
