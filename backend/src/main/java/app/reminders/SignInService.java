package app.reminders;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Is this the right password for this email? Repeated failures make the caller wait (PLAN.md decision 9). */
@Service
class SignInService implements SignInUseCase {
    private static final int PER_EMAIL_AND_ADDRESS = 5;
    private static final int PER_ADDRESS = 50; // so that a stranger cannot lock a user out from elsewhere
    private static final Duration WAIT = Duration.ofMinutes(15);
    private static final String ANY_EMAIL = "";

    private final UserRepository users;
    private final SignInFailureRepository failures;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final String noOnesHash;

    SignInService(
            UserRepository users,
            SignInFailureRepository failures,
            PasswordEncoder passwords,
            TransactionTemplate transaction,
            Clock clock) {
        this.users = users;
        this.failures = failures;
        this.passwords = passwords;
        this.transaction = transaction;
        this.clock = clock;
        this.noOnesHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Override
    public SignedInUser check(Credentials credentials, String address) {
        String email = credentials.email();
        String password = credentials.password();
        countAttempt(email, address);
        var user = users.findByEmail(email);
        // an unknown email costs the same time as a wrong password
        boolean right = passwords.matches(password, user.map(UserRepository.User::passwordHash).orElse(noOnesHash));
        if (!right || user.isEmpty()) {
            throw new Refusal.WrongCredentials();
        }
        failures.forget(address, email);
        failures.uncount(address, ANY_EMAIL); // not forgotten: an own account must not reset the address
        return new SignedInUser(user.get().id(), user.get().email(), user.get().passwordVersion());
    }

    /**
     * Every attempt is counted before the password is looked at, and taken back if it was right. Counting
     * afterwards would let any number of requests at the same moment through.
     */
    private void countAttempt(String email, String address) {
        Instant now = clock.instant();
        failures.deleteExpired(now);
        // a refusal rolls both counts back
        transaction.executeWithoutResult(status -> {
            count(address, ANY_EMAIL, PER_ADDRESS, now);
            count(address, email, PER_EMAIL_AND_ADDRESS, now);
        });
    }

    private void count(String address, String email, int limit, Instant now) {
        if (!failures.count(address, email, limit, now, now.plus(WAIT))) {
            var left = Duration.between(now, failures.expiresAt(address, email));
            throw new Refusal.TooManyAttempts(left);
        }
    }
}
